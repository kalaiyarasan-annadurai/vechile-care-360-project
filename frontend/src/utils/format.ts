import dayjs from 'dayjs';
import { apiClient } from '../api/client';

export function formatCurrency(amount: number | string | null | undefined): string {
  if (amount === null || amount === undefined) return '—';
  const num = typeof amount === 'string' ? parseFloat(amount) : amount;
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 2,
  }).format(Number.isNaN(num) ? 0 : num);
}

export function formatDateTime(iso: string | null | undefined): string {
  if (!iso) return '—';
  return dayjs(iso).format('DD MMM YYYY, HH:mm');
}

export function formatDate(iso: string | null | undefined): string {
  if (!iso) return '—';
  return dayjs(iso).format('DD MMM YYYY');
}

/**
 * Format Indian vehicle registration numbers in uppercase with spaces:
 * "Tn11bs4050" -> "TN 11 BS 4050"
 * "TN70D5313"  -> "TN 70 D 5313"
 * "tn 70-d-5313" -> "TN 70 D 5313"
 * "22bh1234aa" -> "22 BH 1234 AA"
 */
export function formatVehicleRegNo(raw: string | null | undefined): string {
  if (!raw) return '';
  const trimmed = raw.trim();
  if (!trimmed) return '';
  const compact = trimmed.replace(/[^A-Za-z0-9]/g, '').toUpperCase();
  if (!compact) return '';

  const std = compact.match(/^([A-Z]{2})(\d{1,2})([A-Z]{0,3})(\d{1,4})$/);
  if (std) {
    return [std[1], std[2], std[3], std[4]].filter(Boolean).join(' ');
  }

  const bh = compact.match(/^(\d{2})(BH)(\d{1,4})([A-Z]{1,2})$/);
  if (bh) {
    return [bh[1], bh[2], bh[3], bh[4]].join(' ');
  }

  return trimmed.toUpperCase().replace(/[-_]+/g, ' ').replace(/\s+/g, ' ').trim();
}

/**
 * Offline India Post PIN code -> State/UT prefix lookup.
 * Returns null if the PIN is incomplete or unrecognized so manual entry always works.
 */
export function lookupStateFromPostalCode(pin: string | null | undefined): string | null {
  const digits = (pin || '').replace(/\D/g, '');
  if (digits.length !== 6) return null;

  const p3 = parseInt(digits.slice(0, 3), 10);
  const p2 = parseInt(digits.slice(0, 2), 10);

  // Specific 3-digit overrides
  if (p3 === 605 || p3 === 609 || p3 === 673) return 'Puducherry';
  if (p3 === 682) return 'Kerala';
  if (p3 === 403) return 'Goa';
  if (p3 === 744) return 'Andaman and Nicobar Islands';
  if (p3 === 737) return 'Sikkim';
  if (p3 === 790 || p3 === 791 || p3 === 792) return 'Arunachal Pradesh';
  if (p3 === 793 || p3 === 794) return 'Meghalaya';
  if (p3 === 795) return 'Manipur';
  if (p3 === 796) return 'Mizoram';
  if (p3 === 797 || p3 === 798) return 'Nagaland';
  if (p3 === 799) return 'Tripura';
  if (p3 === 396) return 'Dadra and Nagar Haveli and Daman and Diu';
  if (p3 === 160) return 'Chandigarh';
  if (p3 === 194) return 'Ladakh';

  // Standard 2-digit India Post circle mapping
  if (p2 === 11) return 'Delhi';
  if (p2 === 12 || p2 === 13) return 'Haryana';
  if (p2 >= 14 && p2 <= 16) return 'Punjab';
  if (p2 === 17) return 'Himachal Pradesh';
  if (p2 === 18 || p2 === 19) return 'Jammu and Kashmir';
  if (p2 >= 20 && p2 <= 28) return 'Uttar Pradesh';
  if (p2 >= 30 && p2 <= 34) return 'Rajasthan';
  if (p2 >= 36 && p2 <= 39) return 'Gujarat';
  if (p2 >= 40 && p2 <= 44) return 'Maharashtra';
  if (p2 >= 45 && p2 <= 48) return 'Madhya Pradesh';
  if (p2 === 49) return 'Chhattisgarh';
  if (p2 === 50) return 'Telangana';
  if (p2 >= 51 && p2 <= 53) return 'Andhra Pradesh';
  if (p2 >= 56 && p2 <= 59) return 'Karnataka';
  if (p2 >= 60 && p2 <= 64) return 'Tamil Nadu';
  if (p2 >= 67 && p2 <= 69) return 'Kerala';
  if (p2 >= 70 && p2 <= 74) return 'West Bengal';
  if (p2 >= 75 && p2 <= 77) return 'Odisha';
  if (p2 === 78) return 'Assam';
  if (p2 >= 80 && p2 <= 85) return 'Bihar';

  return null;
}

export async function downloadAuthorizedPdf(path: string, filename: string): Promise<void> {
  const response = await apiClient.get(path, { responseType: 'blob' });
  const url = URL.createObjectURL(new Blob([response.data], { type: 'application/pdf' }));
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  link.remove();
  setTimeout(() => URL.revokeObjectURL(url), 5000);
}

export function openWhatsappShare(phone: string | null | undefined, message: string): void {
  const digits = (phone || '').replace(/[^0-9]/g, '');
  const target = digits.length === 10 ? `91${digits}` : digits;
  const base = target ? `https://wa.me/${target}` : 'https://wa.me/';
  window.open(`${base}?text=${encodeURIComponent(message)}`, '_blank', 'noopener,noreferrer');
}
