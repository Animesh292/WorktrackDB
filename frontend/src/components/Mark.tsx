/** The sign of WorkTrack: a track that climbs to the next station. */
export function Mark() {
  return (
    <svg className="mark" viewBox="0 0 32 32" aria-hidden="true">
      <rect width="32" height="32" rx="9" fill="#0d4c5b" />
      <path d="M5.500 22.500h3.500c7.500 0 4.500-11 12-11" fill="none" stroke="#fff" strokeWidth="3" strokeLinecap="round" />
      <circle cx="22" cy="11.500" r="4.500" fill="#f5b32e" stroke="#0d4c5b" strokeWidth="2" />
    </svg>
  )
}
