import MuiBadge from '@mui/material/Badge';
import MuiButton, { type ButtonProps as MuiButtonProps } from '@mui/material/Button';
import MuiIconButton, { type IconButtonProps as MuiIconButtonProps } from '@mui/material/IconButton';
import type { ComponentProps } from 'react';
import { Icon, type IconName } from './Icon';
import { Tip } from './Tip';

export type ButtonVariant = 'primary' | 'secondary' | 'text' | 'danger';

const looks = {
  primary: { variant: 'contained' },
  secondary: { variant: 'outlined' },
  text: { variant: 'text' },
  danger: { variant: 'contained', color: 'error' },
} as const;

export function BaseButton({
  icon,
  variant = 'secondary',
  ...props
}: Omit<MuiButtonProps, 'color' | 'startIcon' | 'variant'> & { icon?: IconName; variant?: ButtonVariant }) {
  return <MuiButton {...looks[variant]} startIcon={icon && <Icon name={icon} size={18} />} {...props} />;
}

export function BaseIconButton({
  badge,
  icon,
  label,
  ...props
}: Omit<MuiIconButtonProps, 'aria-label' | 'children'> & { badge?: number; href?: string; icon: IconName; label: string; rel?: string; target?: string }) {
  return (
    <MuiIconButton aria-label={label} title={label} {...props}>
      {badge ? (
        <MuiBadge badgeContent={badge} color="primary" max={99}>
          <Icon name={icon} size={18} />
        </MuiBadge>
      ) : (
        <Icon name={icon} size={18} />
      )}
    </MuiIconButton>
  );
}

export function IconButton({ disabled, label, ...props }: ComponentProps<typeof BaseIconButton>) {
  const button = <BaseIconButton disabled={disabled} label={label} {...props} title={undefined} />;
  return <Tip title={label}>{disabled ? <span className="inline-flex">{button}</span> : button}</Tip>;
}

const look = (large: boolean, primary: boolean) => ({ size: large ? 'medium' : 'small', variant: primary ? 'primary' : 'secondary' }) as const;

export function AddButton({ disabled, icon = 'plus', label, large = false, onClick, primary = false }: { disabled?: boolean; icon?: IconName; label: string; large?: boolean; onClick?: () => void; primary?: boolean }) {
  const button = (
    <BaseButton {...look(large, primary)} aria-label={label} className="add-button" disabled={disabled} onClick={onClick} type="button">
      <Icon name={icon} size={18} />
    </BaseButton>
  );
  return <Tip title={label}>{disabled ? <span className="inline-flex">{button}</span> : button}</Tip>;
}

export function Button({
  disabled,
  icon,
  label,
  large = false,
  onClick,
  pressed,
  primary = pressed ?? false,
  submit = false,
}: {
  disabled?: boolean;
  icon?: IconName;
  label: string;
  large?: boolean;
  onClick?: () => void;
  pressed?: boolean;
  primary?: boolean;
  submit?: boolean;
}) {
  return (
    <BaseButton
      {...look(large, primary)}
      aria-pressed={pressed}
      className="w-fit shrink-0"
      disabled={disabled}
      icon={icon}
      onClick={onClick}
      type={submit ? 'submit' : 'button'}
    >
      {label}
    </BaseButton>
  );
}

export function ButtonLink({ icon, label, large = false, primary = false, state, to }: { icon?: IconName; label: string; large?: boolean; primary?: boolean; state?: unknown; to: string }) {
  return (
    <BaseButton {...look(large, primary)} {...{ state }} className="w-fit shrink-0" href={to} icon={icon}>
      {label}
    </BaseButton>
  );
}

export function ButtonAnchor({ href, label, large = false, primary = false }: { href: string; label: string; large?: boolean; primary?: boolean }) {
  return (
    <BaseButton {...look(large, primary)} {...{ rel: 'noopener noreferrer', target: '_blank' }} className="w-fit shrink-0" href={href} LinkComponent="a">
      {label}
    </BaseButton>
  );
}

export function IconLink({ badge, icon, label, to }: { badge?: number; icon: IconName; label: string; to: string }) {
  return <IconButton badge={badge} href={to} icon={icon} label={label} />;
}

export function TextButton({
  'aria-controls': ariaControls,
  'aria-expanded': ariaExpanded,
  danger = false,
  disabled,
  icon,
  label,
  onClick,
}: {
  'aria-controls'?: string;
  'aria-expanded'?: boolean;
  danger?: boolean;
  disabled?: boolean;
  icon?: IconName;
  label: string;
  onClick: () => void;
}) {
  return (
    <BaseButton
      aria-controls={ariaControls}
      aria-expanded={ariaExpanded}
      className={`w-fit ${danger ? 'text-danger' : ''}`}
      disabled={disabled}
      icon={icon}
      onClick={onClick}
      size="small"
      variant="text"
    >
      {label}
    </BaseButton>
  );
}
