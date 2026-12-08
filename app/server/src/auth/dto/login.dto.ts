import { Transform } from 'class-transformer';
import { IsEmail, IsOptional, IsString, MaxLength, ValidateIf } from 'class-validator';
import { TrimmedLowercase } from '../../validation/trimmed.decorator';

export class LoginDto {
  @ValidateIf((input: LoginDto) => input.email === undefined)
  @IsString({ message: 'Enter your email or handle.' })
  @Transform(({ value }) => (typeof value === 'string' ? value.trim().replace(/^@/, '').toLowerCase() : value))
  login?: string;

  @IsOptional()
  @IsEmail({}, { message: 'Enter a valid email address.' })
  @TrimmedLowercase()
  email?: string;

  @IsString()
  @MaxLength(128, { message: 'Passwords are at most 128 characters long.' })
  password!: string;
}
