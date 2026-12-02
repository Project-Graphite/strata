import { useState } from 'react';
import { Button, IconButton } from './Button';
import { Dialog } from './Dialog';
import { DialogActions } from './DialogActions';
import { Hint } from './Hint';
import { useSnackbar } from './Snackbar';

export function Copyable({ compact = false, label, value }: { compact?: boolean; label?: string; value: string }) {
  const [copied, setCopied] = useState(false);
  const [manualCopy, setManualCopy] = useState(false);
  const show = useSnackbar();
  return (
    <div className="grid min-w-0 gap-1">
      {label && <span className="text-small text-muted">{label}</span>}
      <div className="flex items-start gap-2">
        {(!compact || manualCopy) && <code className="mono-sm block min-w-0 flex-1 break-all rounded-field border border-line p-3 text-ink select-all">{value}</code>}
        <IconButton
          icon={copied ? 'check-mark' : 'copy'}
          label={copied ? 'Copied' : compact ? 'Copy link' : 'Copy'}
          onClick={() =>
            void navigator.clipboard.writeText(value).then(
              () => {
                setCopied(true);
                window.setTimeout(() => setCopied(false), 2000);
              },
              () => {
                if (compact) setManualCopy(true);
                show({ message: compact ? 'Could not copy link.' : 'Could not copy. Select the text and copy it yourself.', tone: 'error' });
              },
            )
          }
        />
      </div>
    </div>
  );
}

export function SecretDialog({ hint, onClose, title, value }: { hint: string; onClose: () => void; title: string; value: string }) {
  return (
    <Dialog dismissible={false} onClose={onClose} title={title}>
      <div className="mt-5 grid gap-4">
        <Hint>{hint}</Hint>
        <Copyable value={value} />
        <DialogActions>
          <Button label="Done" large onClick={onClose} primary />
        </DialogActions>
      </div>
    </Dialog>
  );
}
