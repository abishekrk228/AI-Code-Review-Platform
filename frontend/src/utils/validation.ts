const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;
const USERNAME_REGEX = /^[a-zA-Z0-9._ -]+$/;

export interface LoginFormValues {
  email: string;
  password: string;
}

export interface RegisterFormValues {
  username: string;
  email: string;
  password: string;
  confirmPassword: string;
}

export type FieldErrors<T> = Partial<Record<keyof T, string>>;

export function validateLoginForm(values: LoginFormValues): FieldErrors<LoginFormValues> {
  const errors: FieldErrors<LoginFormValues> = {};
  const email = values.email.trim();

  if (!email) {
    errors.email = 'Email is required.';
  } else if (!EMAIL_REGEX.test(email)) {
    errors.email = 'Please enter a valid email address.';
  }

  if (!values.password) {
    errors.password = 'Password is required.';
  }

  return errors;
}

export interface PasswordRuleResult {
  minLength: boolean;
  hasUpper: boolean;
  hasLower: boolean;
  hasNumber: boolean;
}

export function evaluatePasswordRules(password: string): PasswordRuleResult {
  return {
    minLength: password.length >= 8 && password.length <= 72,
    hasUpper: /[A-Z]/.test(password),
    hasLower: /[a-z]/.test(password),
    hasNumber: /\d/.test(password),
  };
}

export function getPasswordStrength(password: string): {
  score: number;
  label: string;
} {
  if (!password) {
    return { score: 0, label: '' };
  }
  const rules = evaluatePasswordRules(password);
  let score = 0;
  if (rules.minLength) score += 1;
  if (rules.hasUpper) score += 1;
  if (rules.hasLower) score += 1;
  if (rules.hasNumber) score += 1;
  if (password.length >= 12 || /[^a-zA-Z0-9]/.test(password)) {
    score = Math.min(4, score + 0.5);
  }

  const rounded = Math.round(score);
  if (rounded <= 1) return { score: 1, label: 'Weak' };
  if (rounded === 2) return { score: 2, label: 'Fair' };
  if (rounded === 3) return { score: 3, label: 'Good' };
  return { score: 4, label: 'Strong' };
}

export function validateRegisterForm(
  values: RegisterFormValues
): FieldErrors<RegisterFormValues> {
  const errors: FieldErrors<RegisterFormValues> = {};
  const username = values.username.trim();
  const email = values.email.trim();

  if (!username) {
    errors.username = 'Username is required.';
  } else if (username.length < 3 || username.length > 50) {
    errors.username = 'Username must be between 3 and 50 characters.';
  } else if (!USERNAME_REGEX.test(username)) {
    errors.username =
      'Username can only contain letters, numbers, spaces, dots, underscores, and hyphens.';
  }

  if (!email) {
    errors.email = 'Email is required.';
  } else if (!EMAIL_REGEX.test(email)) {
    errors.email = 'Please enter a valid email address.';
  } else if (email.length > 255) {
    errors.email = 'Email must not exceed 255 characters.';
  }

  if (!values.password) {
    errors.password = 'Password is required.';
  } else {
    const rules = evaluatePasswordRules(values.password);
    if (!rules.minLength) {
      errors.password = 'Password must be between 8 and 72 characters.';
    } else if (!rules.hasUpper || !rules.hasLower || !rules.hasNumber) {
      errors.password =
        'Password must include an uppercase letter, a lowercase letter, and a number.';
    }
  }

  if (!values.confirmPassword) {
    errors.confirmPassword = 'Please confirm your password.';
  } else if (values.confirmPassword !== values.password) {
    errors.confirmPassword = 'Passwords do not match.';
  }

  return errors;
}
