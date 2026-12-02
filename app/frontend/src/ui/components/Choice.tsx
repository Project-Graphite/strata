import MuiCheckbox from '@mui/material/Checkbox';
import FormControlLabel from '@mui/material/FormControlLabel';
import MuiRadio from '@mui/material/Radio';
import { useState, type ChangeEvent, type InputHTMLAttributes, type ReactNode } from 'react';

type ChoiceProps = Omit<InputHTMLAttributes<HTMLInputElement>, 'size' | 'type'> & { label?: ReactNode };

function Choice({
  checked,
  className,
  defaultChecked,
  disabled,
  indeterminate,
  kind,
  label,
  name,
  onChange,
  value,
  ...input
}: ChoiceProps & { indeterminate?: boolean; kind: 'checkbox' | 'radio' }) {
  const [pressed, setPressed] = useState(false);
  const shared = {
    checked,
    className: label ? undefined : className,
    'data-pressed': pressed || undefined,
    defaultChecked,
    disabled,
    name,
    onChange: (event: ChangeEvent<HTMLInputElement>) => {
      setPressed(true);
      onChange?.(event);
    },
    size: 'small',
    slotProps: { input },
    value,
  } as const;
  const control = kind === 'checkbox' ? <MuiCheckbox {...shared} indeterminate={indeterminate} /> : <MuiRadio {...shared} />;
  return label ? <FormControlLabel className={className} control={control} disabled={disabled} label={label} /> : control;
}

export function Checkbox(props: ChoiceProps & { indeterminate?: boolean }) {
  return <Choice kind="checkbox" {...props} />;
}

export function Radio(props: ChoiceProps) {
  return <Choice kind="radio" {...props} />;
}
