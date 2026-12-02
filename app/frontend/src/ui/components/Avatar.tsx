import MuiAvatar from '@mui/material/Avatar';
import Badge, { type BadgeProps } from '@mui/material/Badge';

export function Avatar({
  initials,
  name,
  present,
  size = 'md',
  src,
  ...props
}: BadgeProps & {
  initials?: string;
  name: string;
  present?: boolean;
  size?: 'sm' | 'md' | 'lg';
  src?: string;
}) {
  return (
    <Badge
      {...props}
      anchorOrigin={{ horizontal: 'right', vertical: 'bottom' }}
      color="success"
      invisible={!present}
      overlap="circular"
      variant="dot"
    >
      <MuiAvatar alt="" aria-label={present ? `${name}, here now` : name} className={`avatar avatar-${size}`} role="img" src={src}>
        <span aria-hidden="true">{initials ?? name.trim().charAt(0).toUpperCase()}</span>
      </MuiAvatar>
    </Badge>
  );
}
