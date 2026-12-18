import { describe, expect, it } from 'vitest';
import { buildMailtoLink, type EvidenceDraftInput } from './mailto';

const evidence: EvidenceDraftInput = {
  complaintId: '00000000-0000-0000-0000-000000000001',
  incidentTimestamp: '2026-01-01T10:00:00Z',
  riskScore: 88,
  riskLevel: 'HIGH',
  scamCategory: 'KYC_BANK_FRAUD',
  redactedMessage: 'Update & verify #account? 50%\nSecond line',
  extractedIndicators: [{ type: 'PHONE', value: '9000000000', reportedCount: 2 }],
  finalComplaintText: 'First line\r\nSecond line',
};

describe('buildMailtoLink', () => {
  it('encodes special characters and normalizes line breaks', () => {
    const link = buildMailtoLink(evidence);
    expect(link.startsWith('mailto:?subject=')).toBe(true);
    expect(link).toContain('%0D%0A');
    const params = new URL(link).searchParams;
    expect(params.get('subject')).toBe('ScamShield evidence report');
    expect(params.get('body')).toContain('Update & verify #account? 50%\r\nSecond line');
    expect(params.get('body')).toContain('First line\r\nSecond line');
    expect(params.get('body')).toContain('attach the downloaded evidence PDF manually');
    expect(params.get('body')).not.toContain('9000000000');
  });

  it('truncates long Unicode text within the URL limit', () => {
    const link = buildMailtoLink({
      ...evidence, redactedMessage: '😀 & '.repeat(5000), finalComplaintText: 'Long text '.repeat(5000),
    });
    expect(link.length).toBeLessThanOrEqual(1800);
    expect(new URL(link).searchParams.get('body')).toContain('... [truncated - see attached PDF]');
    expect(new URL(link).searchParams.get('body')).toContain('attach the downloaded evidence PDF manually');
  });

  it('handles unpaired surrogates', () => {
    expect(() => buildMailtoLink({ ...evidence, redactedMessage: '\uD800' })).not.toThrow();
  });
});
