import { useId } from 'react';

// Bold monochrome Refract mark with strictly parallel openings (+16°), drawn in currentColor.
export function LogoMark({ className, title }) {
  const id = useId().replace(/[^\w-]/g, '');
  return <svg viewBox="60 198 904 628" className={className} fill="none" stroke="currentColor"
    role={title ? 'img' : undefined} aria-label={title} aria-hidden={title ? undefined : true}>
    <defs>
      <mask id={`${id}-arc`} maskUnits="userSpaceOnUse" x="0" y="0" width="1024" height="1024">
        <rect width="1024" height="1024" fill="#fff" stroke="none" />
        <g transform="translate(512 512) rotate(16)">
          <rect x="-60" y="-420" width="120" height="840" fill="#000" stroke="none" />
        </g>
        <g transform="translate(512 512) rotate(-14)">
          <path d="M 412 0 A 412 92 0 0 1 -412 0" fill="none" stroke="#000" strokeWidth="108" />
        </g>
      </mask>
      <mask id={`${id}-ring`} maskUnits="userSpaceOnUse" x="0" y="0" width="1024" height="1024">
        <rect width="1024" height="1024" fill="#fff" stroke="none" />
        <g transform="translate(512 512) rotate(-14)">
          <circle cx="0" cy="0" r="323" fill="#000" stroke="none" />
          <rect x="-512" y="0" width="1024" height="512" fill="#fff" stroke="none" />
        </g>
      </mask>
    </defs>
    <circle cx="512" cy="512" r="262" strokeWidth="86" mask={`url(#${id}-arc)`} />
    <g mask={`url(#${id}-ring)`}>
      <g transform="translate(512 512) rotate(-14)">
        <ellipse cx="0" cy="0" rx="412" ry="92" strokeWidth="78" />
      </g>
    </g>
  </svg>;
}
