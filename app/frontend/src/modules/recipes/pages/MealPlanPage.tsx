import { useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { AddButton, DatePicker, formatDay, FormDialog, IconButton, LoadError, Placeholder, Select, TextField, useSnackbar } from '../../../ui';
import { useAuth } from '../../../shared/session/auth';
import { addDays, dayKey, weekOf } from '../../agenda/agenda';
import { meals, type Meal, type PlannedMeal, type Recipe } from '../recipes';
import { spaceOptions, useAllSpaces } from '../../spaces/spaces';
import { useWeekStart } from '../../tasks/tasks';
import { useAction } from '../../../shared/api/useAction';
import { useResource } from '../../../shared/api/useResource';
import { RecipesArea } from './RecipesPage';
import { capitalised, formatDate, formatRange } from '../../../shared/lib/time';
import { PeriodNav } from '../../../shared/components/PeriodNav';
import { AddButtonSkeleton, IconButtonSkeleton, rowsOf, SkeletonLine, useRememberedShape } from '../../../shared/components/Skeletons';

const dayRow = 'panel-row grid grid-cols-1 gap-3 sm:grid-cols-3 md:grid-cols-[8rem_repeat(3,minmax(0,1fr))]';

function DayLabel({ day, today }: { day: string; today: string }) {
  return (
    <p className={`m-0 text-small sm:max-md:col-span-3 ${day === today ? 'text-ink' : 'text-muted'}`}>{capitalised(formatDate(day))}</p>
  );
}

export function MealPlanPage() {
  const auth = useAuth();
  const action = useAction();
  const show = useSnackbar();
  const [params, setParams] = useSearchParams();
  const today = dayKey(new Date());
  const weekStart = useWeekStart();
  const start = weekOf(params.get('week') ?? today, weekStart ?? 0);
  const spaces = useAllSpaces();
  const plan = useResource<PlannedMeal[]>(weekStart === undefined ? null : `/me/meal-plan?from=${start}`, true);
  const [adding, setAdding] = useState<{ day: string; meal: Meal }>();
  const [shopping, setShopping] = useState(false);
  const days = Array.from({ length: 7 }, (_, index) => addDays(start, index));
  const go = (next: Record<string, string>) => setParams((current) => ({ ...Object.fromEntries(current), ...next }));
  const planned = useRememberedShape(
    'meal-plan',
    plan.data && days.flatMap((day) => meals.map(({ value }) => plan.data!.filter((entry) => entry.day === day && entry.meal === value).length)),
    [],
  );

  function remove(entry: PlannedMeal) {
    void action.run(async () => {
      await auth.request(`/meal-plan/${entry.id}`, { method: 'DELETE' });
      plan.mutate((current) => current.filter((kept) => kept.id !== entry.id));
      return {
        message: `Removed ${entry.recipe?.title ?? entry.note} from the plan.`,
        undo: async () => {
          const restored = await auth.request<PlannedMeal>('/me/meal-plan', {
            method: 'POST',
            body: JSON.stringify({ day: entry.day, meal: entry.meal, ...(entry.recipe ? { recipeId: entry.recipe.id } : { note: entry.note }) }),
          });
          plan.mutate((current) => [...current, restored]);
          return '';
        },
      };
    }, 'Could not remove the meal');
  }

  return (
    <RecipesArea
      menu={plan.data?.some((entry) => entry.recipe) ? [{ label: 'Make a shopping list', onSelect: () => setShopping(true) }] : undefined}
      toolbar={
        <PeriodNav
          onShift={(step) => go({ week: addDays(start, step * 7) })}
          title={formatRange(start, addDays(start, 6))}
          unit="week"
        />
      }
    >
      {plan.error ? (
        <LoadError error={plan.error} onRetry={plan.reload} />
      ) : !plan.data ? (
        <Placeholder label="Loading the meal plan">
          <ul aria-hidden="true" className="panel-rows">
            {days.map((day, row) => (
              <li className={dayRow} key={day}>
                <DayLabel day={day} today={today} />
                {meals.map(({ value, label }, column) => (
                  <div className="grid min-w-0 content-start gap-1" key={value}>
                    <span className="text-small text-muted">{label}</span>
                    {rowsOf(planned[row * meals.length + column] ?? 0).map((entry) => (
                      <span className="flex min-w-0 items-center gap-1" key={entry}>
                        <SkeletonLine className="min-w-0 flex-1" width="w-3/4" />
                        <IconButtonSkeleton />
                      </span>
                    ))}
                    <AddButtonSkeleton />
                  </div>
                ))}
              </li>
            ))}
          </ul>
        </Placeholder>
      ) : (
        <ul className="panel-rows">
          {days.map((day) => (
            <li className={dayRow} key={day}>
              <DayLabel day={day} today={today} />
              {meals.map(({ value, label }) => {
                const planned = plan.data!.filter((entry) => entry.day === day && entry.meal === value);
                return (
                  <div className="grid min-w-0 content-start gap-1" key={value}>
                    <span className="text-small text-muted">{label}</span>
                    {planned.map((entry) => (
                      <span className="flex min-w-0 items-center gap-1" key={entry.id}>
                        {entry.recipe ? (
                          <Link className="min-w-0 flex-1 wrap-anywhere text-ink sm:truncate" to={`/recipes/${entry.recipe.id}`}>
                            {entry.recipe.title}
                          </Link>
                        ) : (
                          <span className="min-w-0 flex-1 wrap-anywhere text-ink sm:truncate">{entry.note || 'A recipe that was removed'}</span>
                        )}
                        <IconButton
                          disabled={action.busy}
                          icon="x"
                          label={`Remove ${entry.recipe?.title ?? entry.note} from ${label.toLowerCase()} on ${formatDay(day)}`}
                          onClick={() => remove(entry)}
                        />
                      </span>
                    ))}
                    <AddButton label={`Add ${label.toLowerCase()} on ${formatDay(day)}`} onClick={() => setAdding({ day, meal: value })} />
                  </div>
                );
              })}
            </li>
          ))}
        </ul>
      )}
      {adding && (
        <PlanMealDialog
          day={adding.day}
          meal={adding.meal}
          onClose={() => setAdding(undefined)}
          onPlanned={(entry) => plan.mutate((current) => [...current, entry])}
        />
      )}
      {shopping && (
        <FormDialog
          busy={action.busy}
          busyLabel="Making…"
          onClose={() => setShopping(false)}
          onSubmit={(target) => {
            const spaceId = String(new FormData(target).get('spaceId'));
            void action.run(async () => {
              const made = await auth.request<{ listId: string; added: number }>('/me/meal-plan/shopping-list', {
                method: 'POST',
                body: JSON.stringify({ from: start, ...(spaceId ? { spaceId } : {}) }),
              });
              setShopping(false);
              show({
                message: made.added ? `Added ${made.added} ingredient${made.added === 1 ? '' : 's'} to the Shopping list.` : 'Everything is already on the Shopping list.',
                action: { label: 'Open', href: `/tasks?list=${made.listId}` },
              });
              return '';
            }, 'Could not make the shopping list');
          }}
          submitLabel="Make list"
          title="Make a shopping list"
        >
          <Select
            defaultValue=""
            label="Add the ingredients to"
            name="spaceId"
            options={[{ value: '', label: 'Your tasks' }, ...spaceOptions((spaces.data ?? []).filter((space) => space.role !== 'viewer' && !space.archived))]}
          />
        </FormDialog>
      )}
    </RecipesArea>
  );
}

export function PlanMealDialog({
  day,
  meal,
  onClose,
  onPlanned,
  recipe,
}: {
  day?: string;
  meal?: Meal;
  onClose: () => void;
  onPlanned?: (entry: PlannedMeal) => void;
  recipe?: Recipe;
}) {
  const auth = useAuth();
  const saving = useAction();
  const recipes = useResource<Recipe[]>(recipe ? null : '/me/recipes', true);
  const [chosen, setChosen] = useState('');
  const [when, setWhen] = useState({ day: day ?? dayKey(new Date()), meal: meal ?? ('dinner' as Meal) });
  const [error, setError] = useState<string>();
  const choices = recipes.data ?? [];
  const mealLabel = meals.find((option) => option.value === when.meal)!.label;

  return (
    <FormDialog
      busy={saving.busy}
      busyLabel="Adding…"
      onClose={onClose}
      onSubmit={(target) => {
        const note = String(new FormData(target).get('note') ?? '').trim();
        const recipeId = recipe?.id ?? chosen;
        if (!recipeId && !note) {
          setError('Choose a recipe or write what you will eat.');
          return;
        }
        void saving
          .run(async () => {
            onPlanned?.(
              await auth.request<PlannedMeal>('/me/meal-plan', {
                method: 'POST',
                body: JSON.stringify({ day: when.day, meal: when.meal, ...(recipeId ? { recipeId } : { note }) }),
              }),
            );
            return `Planned ${recipe?.title ?? choices.find((candidate) => candidate.id === recipeId)?.title ?? note} for ${mealLabel.toLowerCase()} on ${formatDay(when.day)}.`;
          }, 'Could not plan the meal')
          .then((saved) => saved && onClose());
      }}
      submitLabel="Add to plan"
      title={recipe ? 'Plan a meal' : `${mealLabel} on ${formatDay(when.day, { weekday: 'long', day: 'numeric', month: 'long' })}`}
    >
      {recipe ? (
        <div className="grid gap-4 sm:grid-cols-2">
          <DatePicker label="Day" onChange={(next) => setWhen({ ...when, day: next })} optional={false} value={when.day} />
          <Select label="Meal" onChange={(next) => setWhen({ ...when, meal: next })} options={meals} value={when.meal} />
        </div>
      ) : (
        <>
          {recipes.error ? (
            <LoadError compact error={recipes.error} onRetry={recipes.reload} />
          ) : (
            <Select
              error={error}
              label="Recipe"
              onChange={(next) => {
                setChosen(next);
                setError(undefined);
              }}
              options={choices.map((candidate) => ({ value: candidate.id, label: candidate.title }))}
              placeholder={recipes.data ? (choices.length ? 'Choose a recipe' : 'No recipes yet') : 'Loading recipes…'}
              searchable
              value={chosen}
            />
          )}
          <TextField disabled={Boolean(chosen)} label="Or write what you will eat" maxLength={200} name="note" onInput={() => setError(undefined)} />
        </>
      )}
    </FormDialog>
  );
}
