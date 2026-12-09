import type { ReactNode } from 'react';
import { IconButton, Popover, ToggleButton } from '../../ui';

const icons = ['📝', '📌', '💡', '✅', '📅', '🎯', '📚', '🧠', '🏠', '✈️', '🍳', '💰', '🎉', '🛒', '💪', '🌱', '🎵', '🎨', '🧳', '❤️', '⭐', '🔥', '🚀', '🗂️'];

export function IconPicker({ empty, emptyClassName = 'page-icon page-icon-empty', icon, onPick }: { empty?: ReactNode; emptyClassName?: string; icon: string | null; onPick: (icon: string | null) => void }) {
  return (
    <Popover
      align="start"
      label="Icon"
      panelClassName="icon-picker"
      trigger={icon ?? empty ?? '+'}
      triggerClassName={icon ? 'page-icon' : emptyClassName}
      triggerLabel={icon ? 'Change the icon' : 'Add icon'}
    >
      {(close) => (
        <div className="grid gap-2">
          <div className="grid grid-cols-6 gap-1">
            {icons.map((choice) => (
              <ToggleButton
                aria-label={`Use ${choice}`}
                className="border-0 text-lg"
                key={choice}
                onChange={() => {
                  close();
                  onPick(choice);
                }}
                selected={choice === icon}
                size="small"
                value={choice}
              >
                {choice}
              </ToggleButton>
            ))}
          </div>
          {icon && (
            <IconButton
              icon="x"
              label="Remove the icon"
              onClick={() => {
                close();
                onPick(null);
              }}
            />
          )}
        </div>
      )}
    </Popover>
  );
}
