import { renderToStaticMarkup } from 'react-dom/server';
import { describe, expect, it } from 'vitest';
import EvidenceActions from './EvidenceActions';
import type { ComplaintStatus } from '../types/scamshield';

describe('EvidenceActions', () => {
  it.each<ComplaintStatus | null>(['PENDING_CONFIRMATION', 'DISMISSED', 'EXPIRED', null])(
    'hides evidence actions for %s', (status) => {
      expect(renderToStaticMarkup(<EvidenceActions complaintId="test" status={status} />)).toBe('');
    },
  );

  it('shows both actions for confirmed complaints', () => {
    const html = renderToStaticMarkup(<EvidenceActions complaintId="test" status="CONFIRMED" />);
    expect(html).toContain('Download Evidence PDF');
    expect(html).toContain('Auto-Fill Draft Email');
  });
});
