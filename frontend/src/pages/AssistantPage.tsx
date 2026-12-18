import React, { useEffect, useRef, useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  CircularProgress,
  FormControlLabel,
  Grid2 as Grid,
  IconButton,
  Paper,
  Stack,
  Switch,
  TextField,
  ToggleButton,
  ToggleButtonGroup,
  Typography,
} from '@mui/material';
import {
  DeleteSweep,
  GraphicEq,
  Mic,
  OpenInNew,
  Send,
  SmartToy,
  Stop,
  VolumeOff,
  VolumeUp,
} from '@mui/icons-material';
import { useMutation, useQuery } from '@tanstack/react-query';
import { useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { apiClient, extractErrorMessage, unwrap } from '../api/client';

interface AssistantCard {
  type: string;
  title: string;
  subtitle: string;
  module: string;
  route: string;
}

interface ChatMessage {
  id: string;
  role: 'user' | 'assistant';
  text: string;
  speechText?: string;
  mode?: string;
  cards?: AssistantCard[];
}

interface Capabilities {
  geminiConfigured: boolean;
  model: string;
  canViewFinancial: boolean;
  canViewInventory: boolean;
  canViewWash: boolean;
  canViewVehicles: boolean;
  canViewJobCards: boolean;
}

interface SpeechRecognitionInstance {
  lang: string;
  interimResults: boolean;
  maxAlternatives: number;
  onresult: ((event: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void) | null;
  onerror: ((event: { error: string }) => void) | null;
  onend: (() => void) | null;
  start: () => void;
  stop: () => void;
}

const getSpeechRecognitionCtor = (): (new () => SpeechRecognitionInstance) | null => {
  const w = window as unknown as {
    SpeechRecognition?: new () => SpeechRecognitionInstance;
    webkitSpeechRecognition?: new () => SpeechRecognitionInstance;
  };
  return w.SpeechRecognition || w.webkitSpeechRecognition || null;
};

export const AssistantPage: React.FC = () => {
  const { t, i18n } = useTranslation();
  const navigate = useNavigate();

  const [voiceLang, setVoiceLang] = useState<'en' | 'ta'>(i18n.language === 'ta' ? 'ta' : 'en');
  const [autoSpeak, setAutoSpeak] = useState(true);
  const [isSpeaking, setIsSpeaking] = useState(false);
  const [isListening, setIsListening] = useState(false);
  const [isRecordingClip, setIsRecordingClip] = useState(false);
  const [inputText, setInputText] = useState('');
  const [errorMsg, setErrorMsg] = useState('');
  const [messages, setMessages] = useState<ChatMessage[]>([]);

  const recognitionRef = useRef<SpeechRecognitionInstance | null>(null);
  const recorderRef = useRef<MediaRecorder | null>(null);
  const audioChunksRef = useRef<Blob[]>([]);
  const speechSupported = Boolean(getSpeechRecognitionCtor());

  const { data: capabilities } = useQuery({
    queryKey: ['assistant-capabilities'],
    queryFn: async () => unwrap<Capabilities>(await apiClient.get('/assistant/capabilities')),
  });

  useEffect(() => {
    return () => {
      recognitionRef.current?.stop();
      if (typeof window !== 'undefined' && 'speechSynthesis' in window) {
        window.speechSynthesis.cancel();
      }
    };
  }, []);

  const speakText = (text: string, lang: 'en' | 'ta') => {
    if (typeof window === 'undefined' || !('speechSynthesis' in window) || !text.trim()) return;
    window.speechSynthesis.cancel();
    const utter = new SpeechSynthesisUtterance(text);
    const targetPrefix = lang === 'ta' ? 'ta' : 'en';
    const voices = window.speechSynthesis.getVoices();
    const preferred =
      voices.find((v) => v.lang.toLowerCase().startsWith(lang === 'ta' ? 'ta-in' : 'en-in')) ||
      voices.find((v) => v.lang.toLowerCase().startsWith(targetPrefix));
    if (preferred) utter.voice = preferred;
    utter.lang = lang === 'ta' ? 'ta-IN' : 'en-IN';
    utter.rate = 1.0;
    utter.onstart = () => setIsSpeaking(true);
    utter.onend = () => setIsSpeaking(false);
    utter.onerror = () => setIsSpeaking(false);
    window.speechSynthesis.speak(utter);
  };

  const stopSpeaking = () => {
    if (typeof window !== 'undefined' && 'speechSynthesis' in window) {
      window.speechSynthesis.cancel();
    }
    setIsSpeaking(false);
  };

  const chatMutation = useMutation({
    mutationFn: async (payload: { message?: string; audioBase64?: string; audioMimeType?: string }) => {
      const history = messages.slice(-6).map((m) => ({ role: m.role, text: m.text }));
      return unwrap<{
        replyText: string;
        speechText: string;
        transcript: string;
        language: string;
        mode: string;
        cards: AssistantCard[];
      }>(
        await apiClient.post('/assistant/chat', {
          message: payload.message || '',
          audioBase64: payload.audioBase64 || null,
          audioMimeType: payload.audioMimeType || null,
          language: voiceLang,
          history,
        })
      );
    },
    onSuccess: (res, vars) => {
      setErrorMsg('');
      const userDisplay = vars.message?.trim() || res.transcript || '🎤 Voice query';
      setMessages((prev) => [
        ...prev,
        { id: `u-${Date.now()}`, role: 'user', text: userDisplay },
        {
          id: `a-${Date.now() + 1}`,
          role: 'assistant',
          text: res.replyText,
          speechText: res.speechText,
          mode: res.mode,
          cards: res.cards || [],
        },
      ]);
      if (autoSpeak) {
        speakText(res.speechText || res.replyText, res.language === 'ta' ? 'ta' : 'en');
      }
    },
    onError: (err) => setErrorMsg(extractErrorMessage(err)),
  });

  const handleSendText = (promptOverride?: string) => {
    const text = (promptOverride ?? inputText).trim();
    if (!text || chatMutation.isPending) return;
    if (!promptOverride) setInputText('');
    setErrorMsg('');
    chatMutation.mutate({ message: text });
  };

  const startLiveSpeech = () => {
    const Ctor = getSpeechRecognitionCtor();
    if (!Ctor) return;
    stopSpeaking();
    setErrorMsg('');
    const rec = new Ctor();
    rec.lang = voiceLang === 'ta' ? 'ta-IN' : 'en-IN';
    rec.interimResults = true;
    rec.maxAlternatives = 1;
    let latestTranscript = '';

    rec.onresult = (evt) => {
      let combined = '';
      for (let i = 0; i < evt.results.length; i++) {
        combined += evt.results[i][0].transcript;
      }
      latestTranscript = combined.trim();
      setInputText(latestTranscript);
    };
    rec.onerror = (evt) => {
      setIsListening(false);
      if (evt.error !== 'no-speech' && evt.error !== 'aborted') {
        setErrorMsg(`Mic error: ${evt.error}`);
      }
    };
    rec.onend = () => {
      setIsListening(false);
      if (latestTranscript.trim()) {
        setInputText('');
        chatMutation.mutate({ message: latestTranscript.trim() });
      }
    };

    recognitionRef.current = rec;
    setIsListening(true);
    rec.start();
  };

  const toggleAudioClipFallback = async () => {
    if (isRecordingClip && recorderRef.current) {
      recorderRef.current.stop();
      setIsRecordingClip(false);
      return;
    }
    try {
      stopSpeaking();
      setErrorMsg('');
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      const recorder = new MediaRecorder(stream);
      audioChunksRef.current = [];
      recorder.ondataavailable = (e) => {
        if (e.data.size > 0) audioChunksRef.current.push(e.data);
      };
      recorder.onstop = () => {
        stream.getTracks().forEach((tr) => tr.stop());
        const mimeType = recorder.mimeType || 'audio/webm';
        const blob = new Blob(audioChunksRef.current, { type: mimeType });
        const reader = new FileReader();
        reader.onloadend = () => {
          const dataUrl = String(reader.result || '');
          const base64 = dataUrl.includes(',') ? dataUrl.split(',')[1] : dataUrl;
          if (base64) {
            chatMutation.mutate({ audioBase64: base64, audioMimeType: mimeType });
          }
        };
        reader.readAsDataURL(blob);
      };
      recorderRef.current = recorder;
      recorder.start();
      setIsRecordingClip(true);
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Microphone permission denied');
    }
  };

  const handleMicPress = () => {
    if (isListening) {
      recognitionRef.current?.stop();
      setIsListening(false);
      return;
    }
    if (speechSupported) {
      startLiveSpeech();
    } else {
      void toggleAudioClipFallback();
    }
  };

  const starterChips = [
    t('assistant.starterQueries.todaySummary'),
    ...(capabilities?.canViewInventory !== false ? [t('assistant.starterQueries.lowStock')] : []),
    ...(capabilities?.canViewWash !== false ? [t('assistant.starterQueries.washQueue')] : []),
    t('assistant.starterQueries.bikeOil'),
    t('assistant.starterQueries.tappetNoise'),
    t('assistant.starterQueries.tamilStatus'),
  ];

  return (
    <Box>
      {/* Header & Controls */}
      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', mb: 2, flexWrap: 'wrap', gap: 1.5 }}>
        <Box>
          <Stack direction="row" spacing={1} alignItems="center">
            <SmartToy color="primary" />
            <Typography variant="h5" fontWeight={700}>{t('assistant.title')}</Typography>
          </Stack>
          <Typography variant="body2" color="text.secondary" sx={{ mt: 0.5 }}>
            {t('assistant.subtitle')}
          </Typography>
        </Box>

        <Stack direction="row" spacing={1} flexWrap="wrap" alignItems="center" gap={1}>
          <Chip size="small" color="info" variant="outlined" label={t('assistant.readOnlyBadge')} />
          <Chip
            size="small"
            color={capabilities?.geminiConfigured ? 'success' : 'warning'}
            variant="outlined"
            label={capabilities?.geminiConfigured ? t('assistant.geminiReady') : t('assistant.localFallbackBadge')}
          />
          {messages.length > 0 && (
            <Button size="small" startIcon={<DeleteSweep />} onClick={() => setMessages([])}>
              {t('assistant.clearChat')}
            </Button>
          )}
        </Stack>
      </Box>

      {/* Voice Settings Bar */}
      <Card sx={{ mb: 2 }}>
        <CardContent sx={{ py: 1.5, '&:last-child': { pb: 1.5 } }}>
          <Grid container spacing={1.5} alignItems="center" justifyContent="space-between">
            <Grid size={{ xs: 12, sm: 6 }}>
              <Stack direction="row" spacing={1.5} alignItems="center" flexWrap="wrap">
                <Typography variant="caption" fontWeight={700} color="text.secondary">
                  {t('assistant.voiceLanguage')}:
                </Typography>
                <ToggleButtonGroup
                  size="small"
                  exclusive
                  value={voiceLang}
                  onChange={(_, val) => val && setVoiceLang(val)}
                >
                  <ToggleButton value="en">English (en-IN)</ToggleButton>
                  <ToggleButton value="ta">தமிழ் (ta-IN)</ToggleButton>
                </ToggleButtonGroup>
              </Stack>
            </Grid>
            <Grid size={{ xs: 12, sm: 6 }}>
              <Stack direction="row" spacing={1} alignItems="center" justifyContent={{ xs: 'flex-start', sm: 'flex-end' }}>
                <FormControlLabel
                  control={<Switch size="small" checked={autoSpeak} onChange={(e) => setAutoSpeak(e.target.checked)} />}
                  label={<Typography variant="body2">{t('assistant.autoSpeak')}</Typography>}
                />
                {isSpeaking && (
                  <Button size="small" color="error" variant="outlined" startIcon={<VolumeOff />} onClick={stopSpeaking}>
                    {t('assistant.stopSpeaking')}
                  </Button>
                )}
              </Stack>
            </Grid>
          </Grid>
          {!speechSupported && (
            <Typography variant="caption" color="text.secondary" display="block" sx={{ mt: 0.75 }}>
              {t('assistant.holdFallbackHint')}
            </Typography>
          )}
        </CardContent>
      </Card>

      {errorMsg && <Alert severity="error" sx={{ mb: 2 }}>{errorMsg}</Alert>}

      {/* Big Voice Tap Orb + Prompt Input */}
      <Card sx={{ mb: 2.5, bgcolor: '#0F2942', color: '#FFFFFF' }}>
        <CardContent>
          <Stack spacing={2} alignItems="center">
            <Button
              variant="contained"
              color={isListening || isRecordingClip ? 'error' : 'secondary'}
              size="large"
              onClick={handleMicPress}
              disabled={chatMutation.isPending}
              startIcon={isListening || isRecordingClip ? <Stop /> : <Mic />}
              sx={{
                borderRadius: 99,
                px: 4,
                py: 1.5,
                fontSize: 16,
                fontWeight: 700,
                boxShadow: 4,
              }}
            >
              {isListening
                ? t('assistant.listening')
                : isRecordingClip
                ? t('assistant.recordingAudio')
                : t('assistant.tapToSpeak')}
            </Button>

            {(isListening || isRecordingClip) && (
              <Stack direction="row" spacing={1} alignItems="center">
                <GraphicEq sx={{ color: '#38BDF8' }} />
                <Typography variant="caption" sx={{ color: '#BAE6FD' }}>
                  {voiceLang === 'ta' ? 'தமிழ் (ta-IN)' : 'English (en-IN)'}
                </Typography>
              </Stack>
            )}

            <Box
              component="form"
              onSubmit={(e) => {
                e.preventDefault();
                handleSendText();
              }}
              sx={{ width: '100%', display: 'flex', gap: 1 }}
            >
              <TextField
                fullWidth
                size="small"
                placeholder={t('assistant.typePlaceholder')}
                value={inputText}
                onChange={(e) => setInputText(e.target.value)}
                sx={{
                  bgcolor: '#FFFFFF',
                  borderRadius: 1.5,
                }}
              />
              <Button
                type="submit"
                variant="contained"
                color="primary"
                disabled={!inputText.trim() || chatMutation.isPending}
                endIcon={chatMutation.isPending ? <CircularProgress size={16} color="inherit" /> : <Send />}
                sx={{ flexShrink: 0 }}
              >
                {t('assistant.send')}
              </Button>
            </Box>
          </Stack>
        </CardContent>
      </Card>

      {/* Starter Prompt Chips */}
      <Stack direction="row" spacing={1} flexWrap="wrap" gap={1} sx={{ mb: 2.5 }}>
        {starterChips.map((chip) => (
          <Chip
            key={chip}
            label={chip}
            onClick={() => handleSendText(chip)}
            clickable
            variant="outlined"
            color="primary"
            sx={{ bgcolor: 'background.paper' }}
          />
        ))}
      </Stack>

      {/* Conversation Thread */}
      {messages.length === 0 ? (
        <Paper variant="outlined" sx={{ p: 3, textAlign: 'center', color: 'text.secondary' }}>
          <Typography variant="body2">{t('assistant.emptyPrompt')}</Typography>
        </Paper>
      ) : (
        <Stack spacing={2}>
          {messages.map((msg) => (
            <Card
              key={msg.id}
              variant="outlined"
              sx={{
                bgcolor: msg.role === 'user' ? '#EFF6FF' : 'background.paper',
                borderColor: msg.role === 'user' ? 'primary.light' : 'divider',
              }}
            >
              <CardContent>
                <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 0.75 }}>
                  <Typography variant="caption" fontWeight={700} color={msg.role === 'user' ? 'primary.main' : 'text.secondary'}>
                    {msg.role === 'user' ? 'You' : `VehicleCare 360 AI ${msg.mode ? `(${msg.mode})` : ''}`}
                  </Typography>
                  {msg.role === 'assistant' && (
                    <IconButton
                      size="small"
                      aria-label={t('assistant.listenAgain')}
                      onClick={() => speakText(msg.speechText || msg.text, voiceLang)}
                    >
                      <VolumeUp fontSize="small" />
                    </IconButton>
                  )}
                </Box>

                <Typography variant="body1" sx={{ whiteSpace: 'pre-line' }}>
                  {msg.text}
                </Typography>

                {msg.cards && msg.cards.length > 0 && (
                  <Grid container spacing={1.25} sx={{ mt: 1.5 }}>
                    {msg.cards.map((card, idx) => (
                      <Grid key={`${card.route}-${idx}`} size={{ xs: 12, sm: 6 }}>
                        <Paper variant="outlined" sx={{ p: 1.25, display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 1 }}>
                          <Box sx={{ minWidth: 0 }}>
                            <Chip label={card.type} size="small" sx={{ mb: 0.5 }} />
                            <Typography variant="subtitle2" noWrap>{card.title}</Typography>
                            <Typography variant="caption" color="text.secondary" display="block" noWrap>
                              {card.subtitle}
                            </Typography>
                          </Box>
                          <Button
                            size="small"
                            variant="outlined"
                            endIcon={<OpenInNew />}
                            onClick={() => navigate(card.route)}
                            sx={{ flexShrink: 0 }}
                          >
                            {t('assistant.openRecord')}
                          </Button>
                        </Paper>
                      </Grid>
                    ))}
                  </Grid>
                )}
              </CardContent>
            </Card>
          ))}
        </Stack>
      )}
    </Box>
  );
};
