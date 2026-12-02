import type { ReactNode } from 'react';
import { BaseButton, Button } from './Button';
import { Dialog } from './Dialog';
import { DialogActions } from './DialogActions';

export function FormDialog({
  busy,
  busyLabel,
  children,
  danger = false,
  onClose,
  onSubmit,
  start,
  submitDisabled = false,
  submitLabel,
  title,
}: {
  busy: boolean;
  busyLabel: string;
  children: ReactNode;
  danger?: boolean;
  onClose: () => void;
  onSubmit: (form: HTMLFormElement) => void;
  start?: ReactNode;
  submitDisabled?: boolean;
  submitLabel: string;
  title: string;
}) {
  return (
    <Dialog dismissible={!busy} onClose={onClose} title={title}>
      <form
        className="mt-5 grid min-w-0 grid-cols-1 gap-4"
        noValidate
        onSubmit={(event) => {
          event.preventDefault();
          onSubmit(event.currentTarget);
        }}
      >
        {children}
        <DialogActions start={start}>
          <Button disabled={busy} label="Cancel" large onClick={onClose} />
          {danger ? (
            <BaseButton disabled={busy || submitDisabled} type="submit" variant="danger">
              {busy ? busyLabel : submitLabel}
            </BaseButton>
          ) : (
            <Button disabled={busy || submitDisabled} label={busy ? busyLabel : submitLabel} large primary submit />
          )}
        </DialogActions>
      </form>
    </Dialog>
  );
}
