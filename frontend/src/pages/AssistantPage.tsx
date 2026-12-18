import React, { useEffect, useRef, useState } from 'react';
import {
  Alert,
  Avatar,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  CircularProgress,
  IconButton,
  Paper,
  Stack,
  TextField,
  ToggleButton,
  ToggleButtonGroup,
  Tooltip,
  Typography,
  useMediaQuery,
  useTheme,
} from '@mui/material';
import {
  AutoAwesome,
  DeleteSweep,
  GraphicEq,
  Mic,
  OpenInNew,
  Send,
  Stop,
  VolumeOff,
  VolumeUp,
} from '@mui/icons-material';
import { useMutation, useQuery } from '@tanstack/react-query';
import { useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { apiClient, extractErrorMessage, unwrap } from '../api/client';
import { useAuth } from '../auth/AuthContext';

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

function renderFormattedText(raw: string): React.ReactNode {
  return raw.split('\n').map((line, i) => {
    const cleanLine = line.replace(/^\s*[-*]\s+/, '• ');
    const parts = cleanLine.split(/(\*\*[^*]+\*\*)/g);
    return (
      <Box key={i} component="span" display="block" sx={{ mb: cleanLine.trim() ? 0.35 : 0.75 }}>
        {parts.map((part, idx) =>
          part.startsWith('**') && part.endsWith('**') ? (
            <strong key={idx}>{part.slice(2, -2)}</strong>
          ) : (
            <React.Fragment key={idx}>{part}</React.Fragment>
          )
        )}
      </Box>
    );
  });
}

export const AssistantPage: React.FC = () => {
  const { t, i18n } = useTranslation();
  const { user } = useAuth();
  const navigate = useNavigate();
  const theme = useTheme();
  const isMobile = useMediaQuery(theme.breakpoints.down('md'));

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
  const feedEndRef = useRef<HTMLDivElement | null>(null);
  const speechSupported = Boolean(getSpeechRecognitionCtor());

  const { data: capabilities } = useQuery({
    queryKey: ['assistant-capabilities'],
    queryFn: async () => unwrap<Capabilities>(await apiClient.get('/assistant/capabilities')),
  });

  useEffect(() => {
    feedEndRef.current?.scrollIntoView?.({ behavior: 'smooth' });
  }, [messages.length]);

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

  const shopPrompts = [
    t('assistant.starterQueries.todaySummary'),
    ...(capabilities?.canViewInventory !== false ? [t('assistant.starterQueries.lowStock')] : []),
    ...(capabilities?.canViewWash !== false ? [t('assistant.starterQueries.washQueue')] : []),
  ];

  const techPrompts = [
    t('assistant.starterQueries.bikeOil'),
    t('assistant.starterQueries.tappetNoise'),
    t('assistant.starterQueries.tamilStatus'),
  ];

  return (
    <Box
      sx={{
        display: 'flex',
        flexDirection: 'column',
        height: isMobile ? 'calc(100dvh - 156px)' : 'calc(100dvh - 116px)',
        minHeight: 460,
        maxWidth: 920,
        mx: 'auto',
      }}
    >
      {/* Compact Header Control Bar */}
      <Paper
        elevation={0}
        sx={{
          p: 1.5,
          mb: 1.5,
          borderRadius: 4,
          border: '1px solid rgba(15, 23, 42, 0.08)',
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          flexWrap: 'wrap',
          gap: 1,
        }}
      >
        <Stack direction="row" spacing={1.25} alignItems="center">
          <Avatar
            sx={{
              width: 38,
              height: 38,
              background: 'linear-gradient(135deg, #0B1F3A 0%, #0284C7 100%)',
              boxShadow: '0 4px 12px rgba(2, 132, 199, 0.3)',
            }}
          >
            <AutoAwesome sx={{ fontSize: 20 }} />
          </Avatar>
          <Box>
            <Typography variant="subtitle1" fontWeight={700} sx={{ lineHeight: 1.15 }}>
              {t('assistant.title')}
            </Typography>
            <Stack direction="row" spacing={0.75} alignItems="center" sx={{ mt: 0.25 }}>
              <Chip
                size="small"
                color={capabilities?.geminiConfigured ? 'success' : 'warning'}
                label={capabilities?.geminiConfigured ? t('assistant.geminiReady') : t('assistant.localFallbackBadge')}
                sx={{ height: 20, fontSize: 10 }}
              />
              <Chip
                size="small"
                variant="outlined"
                label={t('assistant.readOnlyBadge')}
                sx={{ height: 20, fontSize: 10, display: { xs: 'none', sm: 'inline-flex' } }}
              />
            </Stack>
          </Box>
        </Stack>

        <Stack direction="row" spacing={0.75} alignItems="center">
          <ToggleButtonGroup
            size="small"
            exclusive
            value={voiceLang}
            onChange={(_, val) => val && setVoiceLang(val)}
            sx={{
              '& .MuiToggleButton-root': {
                py: 0.4,
                px: 1.25,
                fontSize: 12,
                borderRadius: 999,
                textTransform: 'none',
                fontWeight: 600,
              },
            }}
          >
            <ToggleButton value="en">EN</ToggleButton>
            <ToggleButton value="ta">தமிழ்</ToggleButton>
          </ToggleButtonGroup>

          <Tooltip title={t('assistant.autoSpeak')}>
            <IconButton
              size="small"
              color={autoSpeak ? 'secondary' : 'default'}
              onClick={() => {
                if (isSpeaking) stopSpeaking();
                setAutoSpeak((v) => !v);
              }}
              sx={{ bgcolor: autoSpeak ? 'rgba(2, 132, 199, 0.1)' : '#F1F5F9' }}
            >
              {autoSpeak ? <VolumeUp fontSize="small" /> : <VolumeOff fontSize="small" />}
            </IconButton>
          </Tooltip>

          {messages.length > 0 && (
            <Tooltip title={t('assistant.clearChat')}>
              <IconButton size="small" onClick={() => { stopSpeaking(); setMessages([]); }} sx={{ bgcolor: '#F1F5F9' }}>
                <DeleteSweep fontSize="small" />
              </IconButton>
            </Tooltip>
          )}
        </Stack>
      </Paper>

      {errorMsg && <Alert severity="error" sx={{ mb: 1.25, borderRadius: 3 }}>{errorMsg}</Alert>}

      {/* Scrollable Chat Conversation Area */}
      <Box
        sx={{
          flex: 1,
          overflowY: 'auto',
          px: { xs: 0.25, sm: 1 },
          pb: 2,
          display: 'flex',
          flexDirection: 'column',
          gap: 1.5,
        }}
      >
        {messages.length === 0 ? (
          <Box sx={{ my: 'auto', textAlign: 'center', py: 2, px: 1 }}>
            <Box
              sx={{
                width: 64,
                height: 64,
                borderRadius: '50%',
                mx: 'auto',
                mb: 1.5,
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                background: 'radial-gradient(circle, #38BDF8 0%, #0284C7 55%, #0B1F3A 100%)',
                color: '#FFFFFF',
                boxShadow: '0 10px 28px rgba(2, 132, 199, 0.35)',
              }}
            >
              <AutoAwesome sx={{ fontSize: 32 }} />
            </Box>
            <Typography variant="h6" fontWeight={700}>
              {voiceLang === 'ta'
                ? `வணக்கம் ${user?.fullName?.split(' ')[0] || ''}!`
                : `Hi ${user?.fullName?.split(' ')[0] || 'there'}!`}
            </Typography>
            <Typography variant="body2" color="text.secondary" sx={{ maxWidth: 460, mx: 'auto', mt: 0.5, mb: 2.5 }}>
              {t('assistant.subtitle')}
            </Typography>

            <Stack spacing={1.5} maxWidth={680} mx="auto">
              <Stack direction="row" flexWrap="wrap" justifyContent="center" gap={1}>
                {shopPrompts.map((chip) => (
                  <Chip
                    key={chip}
                    label={chip}
                    onClick={() => handleSendText(chip)}
                    clickable
                    color="primary"
                    variant="outlined"
                    sx={{ bgcolor: '#FFFFFF', py: 0.5 }}
                  />
                ))}
              </Stack>
              <Stack direction="row" flexWrap="wrap" justifyContent="center" gap={1}>
                {techPrompts.map((chip) => (
                  <Chip
                    key={chip}
                    label={chip}
                    onClick={() => handleSendText(chip)}
                    clickable
                    color="secondary"
                    variant="outlined"
                    sx={{ bgcolor: '#F0F9FF', py: 0.5 }}
                  />
                ))}
              </Stack>
            </Stack>
          </Box>
        ) : (
          <>
            {messages.map((msg) => {
              const isUser = msg.role === 'user';
              return (
                <Box
                  key={msg.id}
                  sx={{
                    display: 'flex',
                    justifyContent: isUser ? 'flex-end' : 'flex-start',
                    alignItems: 'flex-start',
                    gap: 1,
                  }}
                >
                  {!isUser && (
                    <Avatar
                      sx={{
                        width: 30,
                        height: 30,
                        mt: 0.5,
                        background: 'linear-gradient(135deg, #0B1F3A 0%, #0284C7 100%)',
                        flexShrink: 0,
                      }}
                    >
                      <AutoAwesome sx={{ fontSize: 16 }} />
                    </Avatar>
                  )}

                  <Box sx={{ maxWidth: { xs: 'calc(100% - 42px)', sm: '78%' }, minWidth: 0 }}>
                    <Card
                      sx={{
                        borderRadius: isUser ? '18px 18px 4px 18px' : '18px 18px 18px 4px',
                        background: isUser
                          ? 'linear-gradient(135deg, #0B1F3A 0%, #174578 100%)'
                          : '#FFFFFF',
                        color: isUser ? '#FFFFFF' : 'text.primary',
                        border: isUser ? 'none' : '1px solid rgba(15, 23, 42, 0.08)',
                        boxShadow: isUser
                          ? '0 6px 18px rgba(11, 31, 58, 0.18)'
                          : '0 4px 14px rgba(15, 23, 42, 0.05)',
                      }}
                    >
                      <CardContent sx={{ py: 1.25, px: 1.75, '&:last-child': { pb: 1.25 } }}>
                        <Typography variant="body2" component="div" sx={{ lineHeight: 1.5, fontSize: 14.5, wordBreak: 'break-word' }}>
                          {isUser ? msg.text : renderFormattedText(msg.text)}
                        </Typography>

                        {!isUser && (
                          <Stack direction="row" spacing={1} alignItems="center" sx={{ mt: 1 }}>
                            <Button
                              size="small"
                              variant="text"
                              startIcon={isSpeaking ? <Stop sx={{ fontSize: 16 }} /> : <VolumeUp sx={{ fontSize: 16 }} />}
                              onClick={() => (isSpeaking ? stopSpeaking() : speakText(msg.speechText || msg.text, voiceLang))}
                              sx={{ minHeight: 28, px: 1, fontSize: 12, color: 'secondary.main' }}
                            >
                              {isSpeaking ? t('assistant.stopSpeaking') : t('assistant.listenAgain')}
                            </Button>
                            {msg.mode && (
                              <Typography variant="caption" color="text.secondary" sx={{ fontSize: 10.5 }}>
                                {msg.mode}
                              </Typography>
                            )}
                          </Stack>
                        )}
                      </CardContent>
                    </Card>

                    {msg.cards && msg.cards.length > 0 && (
                      <Stack spacing={1} sx={{ mt: 1 }}>
                        {msg.cards.map((card, idx) => (
                          <Paper
                            key={`${card.route}-${idx}`}
                            onClick={() => navigate(card.route)}
                            sx={{
                              p: 1.25,
                              borderRadius: 3,
                              border: '1px solid rgba(2, 132, 199, 0.25)',
                              bgcolor: '#F8FAFC',
                              display: 'flex',
                              justifyContent: 'space-between',
                              alignItems: 'center',
                              gap: 1,
                              cursor: 'pointer',
                              '&:hover': { bgcolor: '#EFF6FF' },
                            }}
                          >
                            <Box sx={{ minWidth: 0 }}>
                              <Chip label={card.type} size="small" color="secondary" sx={{ height: 20, fontSize: 10, mb: 0.5 }} />
                              <Typography variant="subtitle2" noWrap>{card.title}</Typography>
                              <Typography variant="caption" color="text.secondary" display="block" noWrap>
                                {card.subtitle}
                              </Typography>
                            </Box>
                            <IconButton size="small" color="secondary" aria-label={t('assistant.openRecord')}>
                              <OpenInNew fontSize="small" />
                            </IconButton>
                          </Paper>
                        ))}
                      </Stack>
                    )}
                  </Box>
                </Box>
              );
            })}

            {chatMutation.isPending && (
              <Box sx={{ display: 'flex', alignItems: 'center', gap: 1 }}>
                <Avatar sx={{ width: 30, height: 30, background: 'linear-gradient(135deg, #0B1F3A 0%, #0284C7 100%)' }}>
                  <AutoAwesome sx={{ fontSize: 16 }} />
                </Avatar>
                <Paper sx={{ px: 2, py: 1, borderRadius: '18px 18px 18px 4px', display: 'flex', alignItems: 'center', gap: 1 }}>
                  <CircularProgress size={14} color="secondary" />
                  <Typography variant="caption" color="text.secondary">
                    {voiceLang === 'ta' ? 'பதில் தயாராகிறது...' : 'Checking workshop data...'}
                  </Typography>
                </Paper>
              </Box>
            )}
            <div ref={feedEndRef} />
          </>
        )}
      </Box>

      {/* Sticky Bottom Voice + Text Input Dock */}
      <Paper
        elevation={4}
        sx={{
          p: 1,
          borderRadius: 4,
          border: '1px solid rgba(15, 23, 42, 0.08)',
          bgcolor: '#FFFFFF',
          boxShadow: '0 8px 28px rgba(11, 31, 58, 0.1)',
        }}
      >
        {(isListening || isRecordingClip) && (
          <Box
            sx={{
              mb: 1,
              px: 1.5,
              py: 0.75,
              borderRadius: 3,
              bgcolor: '#0B1F3A',
              color: '#FFFFFF',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
            }}
          >
            <Stack direction="row" spacing={1} alignItems="center">
              <GraphicEq sx={{ color: '#38BDF8' }} />
              <Typography variant="caption" fontWeight={600}>
                {isListening ? t('assistant.listening') : t('assistant.recordingAudio')} ({voiceLang === 'ta' ? 'தமிழ்' : 'EN'})
              </Typography>
            </Stack>
            <Button size="small" color="error" onClick={handleMicPress} sx={{ minHeight: 26, py: 0, color: '#FCA5A5' }}>
              {t('assistant.stopSpeaking')}
            </Button>
          </Box>
        )}

        <Box
          component="form"
          onSubmit={(e) => {
            e.preventDefault();
            handleSendText();
          }}
          sx={{ display: 'flex', alignItems: 'center', gap: 1 }}
        >
          <IconButton
            onClick={handleMicPress}
            disabled={chatMutation.isPending}
            aria-label={t('assistant.tapToSpeak')}
            sx={{
              width: 46,
              height: 46,
              flexShrink: 0,
              color: '#FFFFFF',
              background:
                isListening || isRecordingClip
                  ? 'linear-gradient(135deg, #DC2626 0%, #EF4444 100%)'
                  : 'linear-gradient(135deg, #0B1F3A 0%, #0284C7 100%)',
              boxShadow:
                isListening || isRecordingClip
                  ? '0 4px 16px rgba(220, 38, 38, 0.4)'
                  : '0 4px 14px rgba(2, 132, 199, 0.35)',
              '&:hover': { opacity: 0.92 },
            }}
          >
            {isListening || isRecordingClip ? <Stop /> : <Mic />}
          </IconButton>

          <TextField
            fullWidth
            size="small"
            placeholder={t('assistant.typePlaceholder')}
            value={inputText}
            onChange={(e) => setInputText(e.target.value)}
            InputProps={{
              sx: { borderRadius: 999, bgcolor: '#F8FAFC', pr: 0.5 },
            }}
          />

          <IconButton
            type="submit"
            color="primary"
            disabled={!inputText.trim() || chatMutation.isPending}
            aria-label={t('assistant.send')}
            sx={{
              width: 42,
              height: 42,
              flexShrink: 0,
              bgcolor: inputText.trim() ? 'primary.main' : '#F1F5F9',
              color: inputText.trim() ? '#FFFFFF' : 'text.disabled',
              '&:hover': { bgcolor: 'primary.light' },
            }}
          >
            {chatMutation.isPending ? <CircularProgress size={18} color="inherit" /> : <Send fontSize="small" />}
          </IconButton>
        </Box>
      </Paper>
    </Box>
  );
};
