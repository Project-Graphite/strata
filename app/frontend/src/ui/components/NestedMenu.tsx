import Divider from '@mui/material/Divider';
import Fade from '@mui/material/Fade';
import IconButton from '@mui/material/IconButton';
import MuiMenu from '@mui/material/Menu';
import MenuItem from '@mui/material/MenuItem';
import MenuList from '@mui/material/MenuList';
import Paper from '@mui/material/Paper';
import Popper from '@mui/material/Popper';
import useMediaQuery from '@mui/material/useMediaQuery';
import { useState, type KeyboardEvent, type MouseEvent, type ReactNode } from 'react';
import { Link } from 'react-router';
import { Icon } from './Icon';

export type NestedMenuItem = { label: string; disabled?: boolean; selected?: boolean } & ({ onSelect: () => void } | { href: string } | { items: MenuItems });

export type MenuItems = NestedMenuItem[] | NestedMenuItem[][];

type Parent = NestedMenuItem & { items: MenuItems };

export const menuGroups = <Item,>(items: Item[] | Item[][]) => (items.some(Array.isArray) ? (items as Item[][]) : [items as Item[]]).filter((group) => group.length > 0);

interface Flyout {
  item: Parent;
  anchor: HTMLElement;
  side: 'left' | 'right';
  focus: boolean;
}

function entries(items: MenuItems, { close, open, leave, expanded, hover = true }: { close: () => void; open: (item: Parent, target: HTMLElement, focus: boolean) => void; leave?: () => void; expanded?: string; hover?: boolean }) {
  return menuGroups(items).flatMap((group, index) => [
    ...(index > 0 ? [<Divider key={`divider-${index}`} />] : []),
    ...group.map((item) => entry(item, { close, open, leave, expanded, hover })),
  ]);
}

function entry(item: NestedMenuItem, { close, open, leave, expanded, hover }: { close: () => void; open: (item: Parent, target: HTMLElement, focus: boolean) => void; leave?: () => void; expanded?: string; hover: boolean }) {
  return 'items' in item ? (
      <MenuItem
        aria-expanded={expanded === item.label}
        aria-haspopup="menu"
        className="nested-menu-parent"
        disabled={item.disabled || menuGroups(item.items).length === 0}
        key={item.label}
        onClick={(event) => open(item, event.currentTarget, event.detail === 0)}
        onKeyDown={(event) => {
          if (event.key !== 'ArrowRight') return;
          event.preventDefault();
          open(item, event.currentTarget, true);
        }}
        onMouseEnter={hover ? (event) => open(item, event.currentTarget, false) : undefined}
      >
        <span className="min-w-0 flex-1 truncate">{item.label}</span>
        <Icon name="chevron-right" size={16} />
      </MenuItem>
    ) : 'href' in item ? (
      <MenuItem component={Link} disabled={item.disabled} key={item.label} onClick={close} onMouseEnter={leave} selected={item.selected} to={item.href}>
        {item.label}
      </MenuItem>
    ) : (
      <MenuItem
        disabled={item.disabled}
        key={item.label}
        onClick={() => {
          close();
          item.onSelect();
        }}
        onMouseEnter={leave}
        selected={item.selected}
      >
        {item.label}
      </MenuItem>
    );
}

export function ContextMenu({ at, items, label, onClose }: { at: { x: number; y: number }; items: MenuItems; label: string; onClose: () => void }) {
  const [path, setPath] = useState<Parent[]>([]);
  const level = path.at(-1);
  return (
    <MuiMenu
      anchorPosition={{ left: at.x, top: at.y }}
      anchorReference="anchorPosition"
      onClose={onClose}
      onContextMenu={(event) => {
        event.preventDefault();
        onClose();
      }}
      open
      slotProps={{ list: { 'aria-label': level?.label ?? label }, paper: { className: 'nested-menu min-w-60' } }}
    >
      {level && [
        <MenuItem className="nested-menu-back" key="back" onClick={() => setPath((current) => current.slice(0, -1))}>
          <Icon name="chevron-left" size={16} />
          <span className="font-semibold">{level.label}</span>
        </MenuItem>,
        <Divider key="back-divider" />,
      ]}
      {entries(level ? level.items : items, { close: onClose, hover: false, open: (item) => setPath((current) => [...current, item]) })}
    </MuiMenu>
  );
}

export function NestedMenu({ align = 'end', header, items, keepFocus = true, label, trigger, triggerClassName, triggerLabel }: { align?: 'start' | 'end'; header?: ReactNode; items: MenuItems; keepFocus?: boolean; label: string; trigger: ReactNode; triggerClassName?: string; triggerLabel: string }) {
  const drill = useMediaQuery('(pointer: coarse), (max-width: 47.99rem)');
  const [anchor, setAnchor] = useState<HTMLElement | null>(null);
  const [path, setPath] = useState<Parent[]>([]);
  const [flyout, setFlyout] = useState<Flyout>();
  const [shown, setShown] = useState<Flyout>();
  if (flyout && flyout !== shown) setShown(flyout);
  const close = () => {
    setAnchor(null);
    setPath([]);
    setFlyout(undefined);
  };
  const level = drill ? path.at(-1) : undefined;
  const side = align === 'end' ? 'right' : 'left';

  function open(item: Parent, target: HTMLElement, focus: boolean) {
    if (drill) return setPath((current) => [...current, item]);
    if (flyout?.item === item && !focus) return;
    setFlyout({ item, anchor: target, side: target.getBoundingClientRect().right + 260 < window.innerWidth ? 'right' : 'left', focus });
  }

  const triggerProps = {
    'aria-expanded': Boolean(anchor),
    'aria-haspopup': 'menu' as const,
    'aria-label': triggerLabel,
    onClick: (event: MouseEvent<HTMLButtonElement>) => (anchor ? close() : setAnchor(event.currentTarget)),
    onMouseDown: keepFocus ? (event: MouseEvent<HTMLButtonElement>) => event.preventDefault() : undefined,
    title: triggerLabel,
  };

  return (
    <>
      {triggerClassName ? (
        <button {...triggerProps} className={triggerClassName} type="button">
          {trigger}
        </button>
      ) : (
        <IconButton {...triggerProps}>{trigger}</IconButton>
      )}
      <MuiMenu
        anchorEl={anchor}
        anchorOrigin={{ horizontal: side, vertical: 'bottom' }}
        disableEnforceFocus
        onClose={close}
        open={Boolean(anchor)}
        slotProps={{ list: { 'aria-label': level?.label ?? label }, paper: { className: 'nested-menu min-w-60' } }}
        transformOrigin={{ horizontal: side, vertical: 'top' }}
        variant="menu"
      >
        {header && <li role="none">{header}</li>}
        {level && [
          <MenuItem className="nested-menu-back" key="back" onClick={() => setPath((current) => current.slice(0, -1))}>
            <Icon name="chevron-left" size={16} />
            <span className="font-semibold">{level.label}</span>
          </MenuItem>,
          <Divider key="back-divider" />,
        ]}
        {entries(level ? level.items : items, { close, open, leave: () => setFlyout(undefined), expanded: flyout?.item.label })}
      </MuiMenu>
      {shown && !drill && (
        <Popper anchorEl={shown.anchor} className="nested-menu-flyout" open={Boolean(flyout)} placement={shown.side === 'right' ? 'right-start' : 'left-start'} transition>
          {({ TransitionProps }) => (
            <Fade {...TransitionProps}>
              <Paper className="nested-menu min-w-56">
                <MenuList
                  aria-label={shown.item.label}
                  autoFocusItem={shown.focus}
                  onKeyDown={(event: KeyboardEvent<HTMLUListElement>) => {
                    if (event.key === 'Escape') {
                      event.preventDefault();
                      close();
                    } else if (event.key === 'ArrowLeft') {
                      event.preventDefault();
                      shown.anchor.focus();
                      setFlyout(undefined);
                    }
                  }}
                >
                  {entries(shown.item.items, { close, open: () => undefined })}
                </MenuList>
              </Paper>
            </Fade>
          )}
        </Popper>
      )}
    </>
  );
}
