import { useEdificeClient } from '@edifice.io/react';
import { useTranslation } from 'react-i18next';

const CONTENT_ID_PATTERN =
  /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

interface H5PPrintCardProps {
  node: { attrs: { contentId?: unknown } };
}

/**
 * Static stand-in for an H5P activity on paper: an iframe prints as a blank box, so the
 * print route shows a readable card with the link to the interactive activity instead.
 * Used as the NodeView of the `h5p` node in `useH5PExtensions('print')`.
 */
export function H5PPrintCard({ node }: H5PPrintCardProps) {
  const { appCode } = useEdificeClient();
  const { t } = useTranslation(appCode);
  const contentId = node.attrs.contentId;
  const href =
    typeof contentId === 'string' && CONTENT_ID_PATTERN.test(contentId)
      ? `${window.location.origin}/h5p/embed/${contentId}`
      : null;

  return (
    <div
      className="h5p-activity h5p-print-card border rounded p-16 my-8"
      style={{ breakInside: 'avoid' }}
    >
      <p className="fw-bold mb-4">{t('wiki.h5p.print.title')}</p>
      {href && (
        <a href={href} target="_blank" rel="noopener noreferrer">
          {href}
        </a>
      )}
    </div>
  );
}
