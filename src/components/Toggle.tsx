export function Toggle({
  checked,
  onChange,
  label,
}: {
  checked: boolean;
  onChange: (v: boolean) => void;
  label: string;
}) {
  return (
    <button
      type="button"
      onClick={() => onChange(!checked)}
      className="flex w-full items-center justify-between gap-3 border border-[color:var(--phosphor-dim)]/40 px-3 py-2 text-left text-sm hover:border-[color:var(--phosphor)]"
    >
      <span>{label}</span>
      <span
        className={
          "border px-2 py-0.5 text-[10px] uppercase tracking-widest " +
          (checked
            ? "border-[color:var(--phosphor)] bg-[color:var(--phosphor)] text-black"
            : "border-[color:var(--phosphor-dim)] text-[color:var(--phosphor-dim)]")
        }
      >
        {checked ? "on" : "off"}
      </span>
    </button>
  );
}
