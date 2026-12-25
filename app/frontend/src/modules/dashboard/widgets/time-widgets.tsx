import { useState } from 'react';
import { Link } from 'react-router';
import { formatDay, IconButton, LoadError, type TagColor } from '../../../ui';
import { addDays, entryDay, monthDays, shiftMonth, useAgenda } from '../../agenda/agenda';
import { useWeekStart } from '../../tasks/tasks';
import { profileDay } from '../../../shared/lib/time';

export function CalendarWidget() {
  const today = profileDay();
  const [month, setMonth] = useState(today.slice(0, 7));
  const { from, to } = monthDays(`${month}-01`, useWeekStart() ?? 0);
  const agenda = useAgenda(from, to);
  const busy = new Map<string, TagColor[]>();
  for (const entry of agenda.data ?? []) busy.set(entryDay(entry), [...(busy.get(entryDay(entry)) ?? []), agenda.colourOf(entry)]);
  const days = Array.from({ length: 42 }, (_, index) => addDays(from, index));
  return (
    <div className="grid gap-2">
      <div className="flex items-center justify-between gap-2">
        <span className="text-body text-ink">{formatDay(`${month}-01`, { month: 'long', year: 'numeric' })}</span>
        <span className="-mr-1.5 flex items-center">
          <IconButton icon="chevron-left" label="Previous month" onClick={() => setMonth(shiftMonth(month, -1))} size="small" />
          <IconButton icon="chevron-right" label="Next month" onClick={() => setMonth(shiftMonth(month, 1))} size="small" />
        </span>
      </div>
      <div className="widget-calendar">
        {days.slice(0, 7).map((day) => (
          <span aria-hidden="true" className="widget-calendar-weekday" key={`weekday-${day}`}>
            {formatDay(day, { weekday: 'narrow' })}
          </span>
        ))}
        {days.map((day) => {
          const colours = busy.get(day) ?? [];
          return (
            <Link
              aria-current={day === today ? 'date' : undefined}
              aria-label={`${formatDay(day, { weekday: 'long', day: 'numeric', month: 'long' })}${colours.length ? `, ${colours.length} planned` : ''}`}
              className={`widget-calendar-day ${day.startsWith(month) ? '' : 'is-outside'}`}
              key={day}
              to={`/agenda/day?date=${day}`}
            >
              {Number(day.slice(8))}
              <span aria-hidden="true" className="widget-calendar-dots">
                {colours.slice(0, 3).map((colour, index) => (
                  <span className={`tag-${colour}`} key={`${colour}-${index}`} />
                ))}
              </span>
            </Link>
          );
        })}
      </div>
      {agenda.error && <LoadError compact error={agenda.error} onRetry={agenda.reload} />}
    </div>
  );
}
