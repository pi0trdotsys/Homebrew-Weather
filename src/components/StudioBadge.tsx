/** The studio's mark and name, signed under the settings the way a config file names its maintainer. Not translated. */
export function StudioBadge() {
  return (
    <div className="flex items-center gap-4 border-t border-dashed border-[color:var(--phosphor-dim)]/40 pt-4">
      <svg
        viewBox="136 122 240 180"
        width="48"
        height="36"
        fill="none"
        stroke="currentColor"
        strokeLinecap="round"
        strokeLinejoin="round"
        aria-hidden="true"
        className="shrink-0"
      >
        <path
          strokeWidth="14"
          d="M190 130q-22 0-22 22v38q0 22-22 22 22 0 22 22v38q0 22 22 22M322 130q22 0 22 22v38q0 22 22 22-22 0-22 22v38q0 22-22 22"
        />
        <path strokeWidth="13" d="M204 275V155l104 120V155" />
        <circle cx="308" cy="285" r="10" fill="currentColor" stroke="none" />
      </svg>
      <p>
        <span className="block text-xs text-[color:var(--phosphor-dim)]"># maintainer</span>
        <span className="font-display text-2xl leading-none crt-glow">
          NullPointer Studio<span className="blink">_</span>
        </span>
      </p>
    </div>
  );
}
