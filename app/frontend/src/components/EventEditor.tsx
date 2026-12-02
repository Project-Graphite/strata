import { useId, useState } from 'react';
import { BaseButton, Button, DatePicker, Select, Sheet, TextAreaField, TextField } from '../ui';
import type { EventDetails } from '../agenda';
import { useAuth } from '../auth';
import { reminderOptions, repeatOptions } from '../tasks';
import { useAction } from '../useAction';
import { atMost, required, useFormErrors, type Check } from '../validation';
import { TimeField } from '../time';

const linkCheck: Check = (value) => (!value.trim() || /^https:\/\/\S+$/.test(value.trim()) ? undefined : 'Use an https:// link.');

export function EventEditor({
  endTime,
  event,
  onClose,
  onSaved,
  startsOn,
  startTime,
}: {
  endTime?: string;
  event?: EventDetails;
  onClose: () => void;
  onSaved: (event: EventDetails) => void;
  startsOn?: string;
  startTime?: string;
}) {
  const auth = useAuth();
  const saving = useAction();
  const form = useFormErrors();
  const formId = useId();
  const [endsOn, setEndsOn] = useState(event?.endsOn ?? '');

  return (
    <Sheet
      footer={
        <>
          <Button disabled={saving.busy} label="Cancel" large onClick={onClose} />
          <BaseButton disabled={saving.busy} form={formId} type="submit" variant="primary">
            {saving.busy ? (event ? 'Saving…' : 'Adding…') : event ? 'Save' : 'Add event'}
          </BaseButton>
        </>
      }
      onClose={onClose}
      title={event ? 'Edit event' : 'New event'}
    >
      <form
        className="grid min-w-0 grid-cols-1 gap-4"
        id={formId}
        noValidate
        onSubmit={(submitted) => {
          submitted.preventDefault();
          const target = submitted.currentTarget;
          if (
            !form.check(target, {
              title: [required('Give the event a title.'), atMost(200, 'Use at most 200 characters.')],
              startsOn: [required('Choose a date.')],
              meetingUrl: [linkCheck],
            })
          ) {
            return;
          }
          const values = new FormData(target);
          const text = (name: string) => String(values.get(name) ?? '').trim();
          const reminder = text('reminderMinutes');
          void saving
            .run(async () => {
              const saved = await auth.request<EventDetails>(event ? `/events/${event.id}` : '/me/events', {
                method: event ? 'PATCH' : 'POST',
                body: JSON.stringify({
                  title: text('title'),
                  startsOn: text('startsOn'),
                  startTime: text('startTime') || null,
                  endsOn: text('endsOn') || text('startsOn'),
                  endTime: text('endTime') || null,
                  repeatRule: text('repeatRule') || null,
                  location: text('location') || null,
                  meetingUrl: text('meetingUrl') || null,
                  description: text('description'),
                  reminderMinutes: reminder ? Number(reminder) : null,
                }),
              });
              onSaved(saved);
              return `${event ? 'Saved' : 'Added'} ${saved.title}.`;
            }, 'Could not save the event')
            .then((saved) => saved && onClose());
        }}
      >
        <TextField autoFocus defaultValue={event?.title} label="Title" maxLength={200} {...form.field('title')} />
        <div className="grid gap-4 sm:grid-cols-2">
          <DatePicker
            defaultValue={event?.startsOn ?? startsOn ?? ''}
            error={form.errors.startsOn}
            label="Starts"
            name="startsOn"
            onChange={(date) => {
              form.field('startsOn').onInput();
              if (endsOn && endsOn < date) setEndsOn('');
            }}
            optional={false}
          />
          <TimeField defaultValue={event?.startTime ?? startTime ?? ''} emptyLabel="All day" label="Start time" name="startTime" />
          <DatePicker label="Ends" name="endsOn" onChange={setEndsOn} placeholder="Same day" value={endsOn} />
          <TimeField defaultValue={event?.endTime ?? endTime ?? ''} emptyLabel="No end time" label="End time" name="endTime" />
          <Select defaultValue={event?.repeatRule ?? ''} label="Repeats" name="repeatRule" options={repeatOptions(event?.repeatRule)} />
          <Select defaultValue={event?.reminderMinutes == null ? '' : String(event.reminderMinutes)} label="Reminder" name="reminderMinutes" options={reminderOptions(event?.reminderMinutes)} />
        </div>
        <TextField defaultValue={event?.location ?? ''} label="Where" maxLength={200} name="location" />
        <TextField defaultValue={event?.meetingUrl ?? ''} inputMode="url" label="Meeting link" {...form.field('meetingUrl')} />
        <TextAreaField defaultValue={event?.description ?? ''} label="Description" maxLength={5000} name="description" rows={3} />
      </form>
    </Sheet>
  );
}
