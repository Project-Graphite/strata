import { useState } from 'react';
import { useNavigate } from 'react-router';
import { ActionsMenu, FormDialog, Hint, IconButton, LoadError, Placeholder } from '../../../ui';
import { useAuth } from '../../../shared/session/auth';
import { ProofFields, proofFrom } from '../../../shared/components/ProofFields';
import { useAction } from '../../../shared/api/useAction';
import { useResource } from '../../../shared/api/useResource';
import { required, useFormErrors } from '../../../shared/lib/validation';
import { Section } from '../../../shared/components/Page';
import { IconButtonSkeleton } from '../../../shared/components/Skeletons';
import { SettingsRow, SettingsRowSkeleton, SettingsRows, type TwoStepStatus } from './SettingsLayout';
import { saveBlob } from '../../files/files';

export function DataSettings() {
  const auth = useAuth();
  const navigate = useNavigate();
  const twoStep = useResource<TwoStepStatus>('/me/two-step', true);
  const exporting = useAction();
  const removal = useAction();
  const removalForm = useFormErrors();
  const [removing, setRemoving] = useState(false);

  if (twoStep.error) return <LoadError error={twoStep.error} onRetry={twoStep.reload} />;
  if (!twoStep.data) {
    return (
      <Placeholder label="Loading your data settings">
        <Section title="Your data">
          <SettingsRows>
            <SettingsRowSkeleton action={<IconButtonSkeleton />} />
            <SettingsRowSkeleton action={<IconButtonSkeleton />} row={1} />
          </SettingsRows>
        </Section>
      </Placeholder>
    );
  }
  const enabled = twoStep.data.enabled;

  return (
    <>
      <Section title="Your data">
        <SettingsRows>
          <SettingsRow
            action={
              <IconButton
                disabled={exporting.busy}
                icon="download"
                label="Export your account details"
                onClick={() =>
                  void exporting.run(async () => {
                    const data = await auth.request<object>('/me/export');
                    saveBlob(new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' }), 'strata-export.json');
                    return 'Your export is downloading.';
                  }, 'Could not export your account details')
                }
              />
            }
            label="Export"
          >
            Your account details, as a JSON file.
          </SettingsRow>
          <SettingsRow
            action={<ActionsMenu items={[{ label: 'Delete account…', onSelect: () => setRemoving(true) }]} name="your account" />}
            label="Delete account"
          >
            Permanently delete your account, personal items and files, and any spaces where you’re the only member.
          </SettingsRow>
        </SettingsRows>
      </Section>

      {removing && (
        <FormDialog
          busy={removal.busy}
          busyLabel="Deleting…"
          onClose={() => setRemoving(false)}
          onSubmit={(target) => {
            if (
              !removalForm.check(target, {
                password: [required('Enter your password to confirm.')],
                ...(enabled ? { code: [required('Enter a code to confirm.')] } : {}),
              })
            ) {
              return;
            }
            void removal
              .run(async () => {
                await auth.deleteAccount(proofFrom(target));
                return '';
              }, 'Could not delete your account')
              .then((deleted) => deleted && navigate('/'));
          }}
          danger
          submitLabel="Delete account"
          title="Delete your account?"
        >
          <Hint>
            You can’t undo this. Your contributions to spaces with other members stay there. Backups expire on their usual schedule.
          </Hint>
          <ProofFields form={removalForm} twoStep={enabled} />
        </FormDialog>
      )}
    </>
  );
}
