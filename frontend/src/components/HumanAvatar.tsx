export function HumanAvatar() {
  return (
    <svg
      width="40"
      height="40"
      viewBox="0 0 80 80"
      role="img"
      aria-label="Signed-in portrait"
    >
      <circle cx="40" cy="40" r="38" fill="#3effc0" stroke="#035c67" strokeWidth="3" />
      <ellipse cx="40" cy="34" rx="14" ry="16" fill="#c68642" />
      <path
        d="M26 30c2-12 26-12 28 0 0 0-4-8-14-8s-14 8-14 8z"
        fill="#3b2416"
      />
      <path d="M25 33c1 10 6 16 15 16s14-6 15-16c-3 2-8 3-15 3s-12-1-15-3z" fill="#3b2416" />
      <ellipse cx="40" cy="35" rx="13" ry="15" fill="#d7a06a" />
      <circle cx="35" cy="34" r="1.6" fill="#2b1a12" />
      <circle cx="45" cy="34" r="1.6" fill="#2b1a12" />
      <path d="M36 41c2 2 6 2 8 0" fill="none" stroke="#8a4b2f" strokeWidth="1.4" strokeLinecap="round" />
      <rect x="36" y="48" width="8" height="6" rx="2" fill="#c68642" />
      <path d="M20 70c4-12 12-16 20-16s16 4 20 16" fill="#035c67" />
    </svg>
  );
}
