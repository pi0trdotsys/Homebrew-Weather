import { useI18n } from "@/lib/i18n";
import { addCalendarEvent } from "@/lib/native";
import { toIcs, type CalendarEvent } from "@/lib/calendar-event";

/** "Add to calendar": the phone's own calendar editor with the rain filled in, or an .ics file in a browser. */
export function CalendarButton({ event }: { event: CalendarEvent }) {
  const { t } = useI18n();
  const add = async () => {
    if (await addCalendarEvent(event)) return;
    const url = URL.createObjectURL(new Blob([toIcs(event)], { type: "text/calendar" }));
    const a = document.createElement("a");
    a.href = url;
    a.download = "rain.ics";
    a.click();
    URL.revokeObjectURL(url);
  };
  return (
    <button
      type="button"
      onClick={add}
      className="border border-[color:var(--phosphor-dim)]/40 px-3 py-2 text-xs uppercase tracking-widest hover:border-[color:var(--phosphor)]"
    >
      {t.calendarButton}
    </button>
  );
}
