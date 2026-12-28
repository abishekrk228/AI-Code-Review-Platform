import { AlertCircle, ArrowRight, CheckCircle2, Loader2, Mail } from 'lucide-react';
import { useEffect, useState, type ChangeEvent, type FormEvent } from 'react';
import { useAuth } from '../context/AuthContext';
import { extractApiError } from '../services/api';
import {
  validateLoginForm,
  type FieldErrors,
  type LoginFormValues,
} from '../utils/validation';
import { PasswordField } from './PasswordField';

interface LoginFormProps {
  initialEmail?: string;
  successBanner?: string | null;
  onSuccessBannerDismiss: () => void;
  onSwitchToSignup: () => void;
  onAuthenticated: () => void;
}

export function LoginForm({
  initialEmail = '',
  successBanner,
  onSuccessBannerDismiss,
  onSwitchToSignup,
  onAuthenticated,
}: LoginFormProps) {
  const { login } = useAuth();
  const [values, setValues] = useState<LoginFormValues>({
    email: initialEmail,
    password: '',
  });
  const [errors, setErrors] = useState<FieldErrors<LoginFormValues>>({});
  const [touched, setTouched] = useState<Partial<Record<keyof LoginFormValues, boolean>>>({});
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);

  useEffect(() => {
    if (initialEmail) {
      setValues((prev) => ({ ...prev, email: initialEmail }));
    }
  }, [initialEmail]);

  const handleChange = (event: ChangeEvent<HTMLInputElement>) => {
    const { name, value } = event.target;
    const field = name as keyof LoginFormValues;
    const nextValues = { ...values, [field]: value };
    setValues(nextValues);
    setSubmitError(null);
    if (successBanner) {
      onSuccessBannerDismiss();
    }

    if (touched[field] || errors[field]) {
      const validation = validateLoginForm(nextValues);
      setErrors((prev) => ({ ...prev, [field]: validation[field] }));
    }
  };

  const handleBlur = (field: keyof LoginFormValues) => {
    setTouched((prev) => ({ ...prev, [field]: true }));
    const validation = validateLoginForm(values);
    setErrors((prev) => ({ ...prev, [field]: validation[field] }));
  };

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setSubmitError(null);

    const validationErrors = validateLoginForm(values);
    setErrors(validationErrors);
    setTouched({ email: true, password: true });

    if (Object.keys(validationErrors).length > 0) {
      return;
    }

    setIsSubmitting(true);
    try {
      await login(values);
      onAuthenticated();
    } catch (error) {
      const parsed = extractApiError(error);
      if (Object.keys(parsed.fieldErrors).length > 0) {
        setErrors((prev) => ({
          ...prev,
          email: parsed.fieldErrors.email ?? prev.email,
          password: parsed.fieldErrors.password ?? prev.password,
        }));
      }
      setSubmitError(parsed.message);
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <form className="auth-form" onSubmit={handleSubmit} noValidate>
      <div className="form-header">
        <h2 className="form-title">Welcome back</h2>
        <p className="form-subtitle">Sign in to continue reviewing your repositories.</p>
      </div>

      {successBanner && (
        <div className="alert alert-success" role="status">
          <CheckCircle2 size={18} aria-hidden="true" />
          <span>{successBanner}</span>
        </div>
      )}

      {submitError && (
        <div className="alert alert-error" role="alert">
          <AlertCircle size={18} aria-hidden="true" />
          <span>{submitError}</span>
        </div>
      )}

      <div className="field-group">
        <label className="field-label" htmlFor="login-email">
          Email address
        </label>
        <div className={`input-wrapper ${errors.email ? 'input-error' : ''}`}>
          <Mail className="input-icon" size={17} aria-hidden="true" />
          <input
            id="login-email"
            name="email"
            type="email"
            value={values.email}
            onChange={handleChange}
            onBlur={() => handleBlur('email')}
            placeholder="you@company.com"
            autoComplete="email"
            disabled={isSubmitting}
            aria-invalid={Boolean(errors.email)}
            aria-describedby={errors.email ? 'login-email-error' : undefined}
            className="text-input"
          />
        </div>
        {errors.email && (
          <p id="login-email-error" className="field-error" role="alert">
            {errors.email}
          </p>
        )}
      </div>

      <PasswordField
        id="login-password"
        name="password"
        label="Password"
        value={values.password}
        onChange={handleChange}
        onBlur={() => handleBlur('password')}
        placeholder="Enter your password"
        autoComplete="current-password"
        error={errors.password}
        disabled={isSubmitting}
      />

      <button type="submit" className="submit-button" disabled={isSubmitting}>
        {isSubmitting ? (
          <>
            <Loader2 className="spinner" size={18} aria-hidden="true" />
            <span>Signing in...</span>
          </>
        ) : (
          <>
            <span>Login</span>
            <ArrowRight size={18} aria-hidden="true" />
          </>
        )}
      </button>

      <p className="switch-prompt">
        Don&apos;t have an account?{' '}
        <button
          type="button"
          className="switch-link"
          onClick={onSwitchToSignup}
          disabled={isSubmitting}
        >
          Sign up
        </button>
      </p>
    </form>
  );
}
