import { useState } from 'react';
import { useNavigate, useParams } from 'react-router';
import { ActionsMenu, AddButton, Button, Checkbox, Empty, Fieldset, FormDialog, Hint, LoadError, Meter, Skeleton, TextField, type NestedMenuItem } from '../../../ui';
import { useAuth } from '../../../shared/session/auth';
import { GoalEditor } from '../components/GoalEditor';
import { LinkItemDialog } from '../../../shared/components/LinkItemDialog';
import { DetailState, Page, Section } from '../../../shared/components/Page';
import { AddButtonSkeleton, ButtonSkeleton, HabitRowSkeleton, HintSkeleton, IconButtonSkeleton, rowsOf, SkeletonLine, TaskRowsSkeleton, useRememberedShape } from '../../../shared/components/Skeletons';
import { OpenTask } from '../../tasks/components/OpenTask';
import type { Page as ResultPage } from '../../../shared/api/api';
import { periodLabel, progressText, statusLabels, type GoalDetail, type GoalStatus } from '../goals';
import { HabitRow, type Habit } from '../../habits/habits';
import { useCurrentSpace } from '../../spaces/spaces';
import { dueLabel, taskDetails, TaskRow, type Task } from '../../tasks/tasks';
import { useAction } from '../../../shared/api/useAction';
import { useResource } from '../../../shared/api/useResource';
import { decimalNumber, required, useFormErrors } from '../../../shared/lib/validation';

const emptyTasks = { title: 'No tasks yet', hint: 'Link the tasks that move this goal forward, or add new ones.' };
const emptyHabits = { title: 'No habits yet', hint: 'Choose the habits that build towards this goal.' };

export function GoalPage() {
  const { id = '' } = useParams();
  const auth = useAuth();
  const navigate = useNavigate();
  const { spaceId, space } = useCurrentSpace();
  const goal = useResource<GoalDetail>(`/goals/${id}`, true);
  const action = useAction();
  const progressForm = useFormErrors();
  const [editing, setEditing] = useState(false);
  const [taskEditing, setTaskEditing] = useState<Task | 'new'>();
  const [dialog, setDialog] = useState<'progress' | 'link' | 'habits'>();
  const openTasks = useResource<ResultPage<Task>>(dialog === 'link' ? `${spaceId ? `/spaces/${spaceId}/tasks?` : '/me/tasks?home=account&'}page=1` : null, true);
  const editable = true;
  const [wasEditable, whyLines, metered, targeted, taskRows, detailedTasks, habitRows] = useRememberedShape(
    `goal-${id}`,
    goal.data && [
        Number(editable),
        goal.data.why ? goal.data.why.split('\n').length : 0,
        Number(goal.data.progress !== null),
        Number(goal.data.target !== null),
        goal.data.taskList.length,
        goal.data.taskList.filter((task) => taskDetails(task).length > 0).length,
        goal.data.habits.length,
      ],
    [1, 0, 1, 1, 3, 3, 0],
  );

  const back = { to: '/goals', label: 'Goals' };
  if (!goal.data) {
    return (
      <DetailState back={back} menu={wasEditable > 0} primary={wasEditable > 0 && 'Edit'} resource={goal} thing="Goal">
        {whyLines > 0 && (
          <Section title="Why it matters">
            <p aria-hidden="true" className="m-0">
              {rowsOf(whyLines).map((line) => (
                <SkeletonLine key={line} width={line === whyLines - 1 ? 'w-2/5' : 'w-full'} />
              ))}
            </p>
          </Section>
        )}
        <Section action={wasEditable > 0 && targeted > 0 && <ButtonSkeleton width="w-32" />} title="Progress">
          <div className="grid gap-2">
            {metered > 0 && <Skeleton className="h-1.5 rounded-full" />}
            <HintSkeleton />
          </div>
        </Section>
        <Section
          action={
            wasEditable > 0 && (
              <span className="flex items-center gap-2">
                <IconButtonSkeleton />
                <AddButtonSkeleton />
              </span>
            )
          }
          title="Tasks"
        >
          {taskRows ? (
            <TaskRowsSkeleton detailed={detailedTasks} rows={taskRows} />
          ) : (
            <Empty loading title={emptyTasks.title}>
              {emptyTasks.hint}
            </Empty>
          )}
        </Section>
        <Section action={wasEditable > 0 && <ButtonSkeleton width="w-32" />} title="Habits">
          {habitRows ? (
            <ul aria-hidden="true" className="panel-rows">
              {rowsOf(habitRows).map((row) => (
                <HabitRowSkeleton key={row} row={row} />
              ))}
            </ul>
          ) : (
            <Empty loading title={emptyHabits.title}>
              {emptyHabits.hint}
            </Empty>
          )}
        </Section>
      </DetailState>
    );
  }
  const shown = goal.data;

  function patch(body: object, done: string) {
    return action.run(async () => {
      const saved = await auth.request<GoalDetail>(`/goals/${shown.id}`, { method: 'PATCH', body: JSON.stringify(body) });
      goal.mutate(() => saved);
      return done;
    }, 'Could not change the goal');
  }

  async function link(taskId: string) {
    await auth.request(`/items/${shown.id}/links`, { method: 'POST', body: JSON.stringify({ targetId: taskId, kind: 'reference' }) });
    goal.reload();
  }

  const statusItems: NestedMenuItem[][] = [
    [
      {
        label: 'Change status',
        items: (['active', 'done', 'dropped'] as GoalStatus[])
          .filter((status) => status !== shown.status)
          .map((status) => ({
            label: status === 'active' ? 'Make active again' : status === 'done' ? 'Mark as done' : 'Drop this goal',
            onSelect: () => void patch({ status }, status === 'done' ? `Marked ${shown.title} as done.` : status === 'dropped' ? `Dropped ${shown.title}.` : `Made ${shown.title} active again.`),
          })),
      },
    ],
    [
      {
        label: 'Move to trash',
        onSelect: () =>
          void action.run(async () => {
            await auth.request(`/items/${shown.id}/trash`, { method: 'POST' });
            navigate('/goals');
            return {
              message: `Moved ${shown.title} to the trash.`,
              undo: async () => {
                await auth.request(`/items/${shown.id}/restore`, { method: 'POST' });
                navigate(`/goals/${shown.id}`);
                return '';
              },
            };
          }, 'Could not move the goal to the trash'),
      },
    ],
  ];

  return (
    <Page
      actions={
        editable && (
          <>
            <ActionsMenu items={statusItems} name={shown.title} />
            <AddButton icon="pencil" label="Edit" large onClick={() => setEditing(true)} primary />
          </>
        )
      }
      back={back}
      description={`${periodLabel(shown.period, shown.startsOn)}${shown.status === 'active' ? '' : ` · ${statusLabels[shown.status]}`}`}
      title={shown.title}
    >
      {shown.why && (
        <Section title="Why it matters">
          <p className="m-0 whitespace-pre-wrap text-ink">{shown.why}</p>
        </Section>
      )}

      <Section
        action={editable && shown.target !== null && <Button label="Update progress" onClick={() => setDialog('progress')} />}
        title="Progress"
      >
        <div className="grid gap-2">
          {shown.progress !== null && <Meter label={`Progress of ${shown.title}`} value={shown.progress} />}
          <Hint>
            {shown.progress !== null && `${Math.round(shown.progress * 100)}% · `}
            {progressText(shown)}
          </Hint>
        </div>
      </Section>

      <Section
        action={
          editable && (
            <span className="flex items-center gap-2">
              <ActionsMenu items={[{ label: 'Link a task…', onSelect: () => setDialog('link') }]} name="tasks" />
              <AddButton label="New task" onClick={() => setTaskEditing('new')} />
            </span>
          )
        }
        title="Tasks"
      >
        {shown.taskList.length === 0 ? (
          <Empty title={emptyTasks.title}>{emptyTasks.hint}</Empty>
        ) : (
          <ul className="panel-rows">
            {shown.taskList.map((task) => (
              <TaskRow
                actions={
                  editable && (
                    <ActionsMenu
                      items={[
                        {
                          label: 'Remove from this goal',
                          onSelect: () =>
                            void action.run(async () => {
                              await auth.request(`/items/${shown.id}/links/${task.linkId}`, { method: 'DELETE' });
                              goal.reload();
                              return {
                                message: `Removed ${task.title} from this goal.`,
                                undo: async () => {
                                  await link(task.id);
                                  return '';
                                },
                              };
                            }, 'Could not remove the task from this goal'),
                        },
                      ]}
                      name={task.title}
                    />
                  )
                }
                disabled={!editable || action.busy}
                key={task.id}
                onEdit={() => setTaskEditing(task)}
                onToggle={() =>
                  void action.run(async () => {
                    await auth.request<Task>(`/tasks/${task.id}/${task.completedAt ? 'reopen' : 'complete'}`, { method: 'POST' });
                    goal.reload();
                    return '';
                  }, 'Could not update the task')
                }
                task={task}
              />
            ))}
          </ul>
        )}
      </Section>

      <Section action={editable && <Button label="Choose habits" onClick={() => setDialog('habits')} />} title="Habits">
        {shown.habits.length === 0 ? (
          <Empty title={emptyHabits.title}>{emptyHabits.hint}</Empty>
        ) : (
          <ul className="panel-rows">
            {shown.habits.map((habit) => (
              <HabitRow habit={habit} key={habit.id} onChange={(next) => goal.mutate((current) => ({ ...current, habits: current.habits.map((kept) => (kept.id === next.id ? next : kept)) }))} />
            ))}
          </ul>
        )}
      </Section>

      {editing && <GoalEditor goal={shown} onClose={() => setEditing(false)} onSaved={(saved) => goal.mutate((current) => ({ ...current, ...saved }))} />}

      {dialog === 'progress' && (
        <FormDialog
          busy={action.busy}
          busyLabel="Saving…"
          onClose={() => setDialog(undefined)}
          onSubmit={(target) => {
            if (!progressForm.check(target, { current: [required('Enter a number such as 12.5.'), decimalNumber] })) return;
            void patch({ current: Number(String(new FormData(target).get('current')).trim().replace(',', '.')) }, `Saved the progress of ${shown.title}.`).then(
              (saved) => saved && setDialog(undefined),
            );
          }}
          submitLabel="Save progress"
          title="Update progress"
        >
          <TextField
            autoFocus
            defaultValue={shown.current ?? 0}
            inputMode="decimal"
            label="So far"
            {...progressForm.field('current')}
          />
        </FormDialog>
      )}

      {dialog === 'link' && (
        <LinkItemDialog
          busy={action.busy}
          choices={openTasks.data?.results.filter((task) => !shown.taskList.some((linked) => linked.id === task.id)).map((task) => ({ value: task.id, label: task.title, hint: dueLabel(task) || undefined }))}
          empty={`Every open task in ${space?.name ?? 'your account'} is already linked.`}
          failure={openTasks.error && <LoadError compact error={openTasks.error} onRetry={openTasks.reload} />}
          noun="task"
          onClose={() => setDialog(undefined)}
          onLink={(taskId) =>
            void action
              .run(async () => {
                await link(taskId);
                return `Linked ${openTasks.data?.results.find((task) => task.id === taskId)?.title ?? 'the task'}.`;
              }, 'Could not link the task')
              .then((done) => done && setDialog(undefined))
          }
          title="Link a task"
        />
      )}

      {dialog === 'habits' && (
        <HabitsDialog
          goal={shown}
          onClose={() => setDialog(undefined)}
          onSaved={(saved) => {
            goal.mutate(() => saved);
            setDialog(undefined);
          }}
        />
      )}

      {taskEditing && (
        <OpenTask
          onChanged={() => goal.reload()}
          onClose={() => setTaskEditing(undefined)}
          onCreated={(saved) =>
            void action.run(async () => {
              await link(saved.id);
              return '';
            }, 'Could not link the task')
          }
          spaceId={spaceId ?? null}
          task={taskEditing === 'new' ? undefined : taskEditing}
        />
      )}
    </Page>
  );
}

function HabitsDialog({ goal, onClose, onSaved }: { goal: GoalDetail; onClose: () => void; onSaved: (goal: GoalDetail) => void }) {
  const auth = useAuth();
  const saving = useAction();
  const habits = useResource<Habit[]>('/me/habits', true);

  return (
    <FormDialog
      busy={saving.busy}
      busyLabel="Saving…"
      onClose={onClose}
      onSubmit={(target) => {
        const habitIds = new FormData(target).getAll('habitId').map(String);
        void saving.run(async () => {
          onSaved(await auth.request<GoalDetail>(`/goals/${goal.id}/habits`, { method: 'PUT', body: JSON.stringify({ habitIds }) }));
          return `Saved the habits for ${goal.title}.`;
        }, 'Could not save the habits');
      }}
      submitDisabled={!habits.data}
      submitLabel="Save habits"
      title="Habits for this goal"
    >
      {habits.error ? (
        <LoadError compact error={habits.error} onRetry={habits.reload} />
      ) : !habits.data ? (
        <div className="grid gap-3">
          {rowsOf(3).map((row) => (
            <SkeletonLine key={row} width="w-1/2" />
          ))}
        </div>
      ) : habits.data.length === 0 ? (
        <Hint>You have no habits yet.</Hint>
      ) : (
        <Fieldset className="gap-3" legend="Follow these habits">
          {habits.data.map((habit) => (
            <Checkbox defaultChecked={goal.habits.some((followed) => followed.id === habit.id)} key={habit.id} label={habit.name} name="habitId" value={habit.id} />
          ))}
        </Fieldset>
      )}
    </FormDialog>
  );
}
