import { AlertCircle, Check, Loader2, Mail, User as UserIcon, UserPlus } from 'lucide-react';
import { useState, type ChangeEvent, type FormEvent } from 'react';
import { useAuth } from '../context/AuthContext';
import { extractApiError } from '../services/api';
import {
  evaluatePasswordRules,
  getPasswordStrength,
  validateRegisterForm,
  type FieldErrors,
  type RegisterFormValues,
} from '../utils/validation';
import { PasswordField } from './PasswordField';

interface RegisterFormProps {
  onRegistered: (email: string) => void;
  onSwitchToLogin: () => void;
}

const INITIAL_VALUES: RegisterFormValues = {
  username: '',
  email: '',
  password: '',
  confirmPassword: '',
};

export function RegisterForm({ onRegistered, onSwitchToLogin }: RegisterFormProps) {
  const { register } = useAuth();
  const [values, setValues] = useState<RegisterFormValues>(INITIAL_VALUES);
  const [errors, setErrors] = useState<FieldErrors<RegisterFormValues>>({});
  const [touched, setTouched] = useState<Partial<Record<keyof RegisterFormValues, boolean>>>({});
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);

  const passwordRules = evaluatePasswordRules(values.password);
  const passwordStrength = getPasswordStrength(values.password);

  const handleChange = (event: ChangeEvent<HTMLInputElement>) => {
    const { name, value } = event.target;
    const field = name as keyof RegisterFormValues;
    const nextValues = { ...values, [field]: value };
    setValues(nextValues);
    setSubmitError(null);

    if (touched[field] || errors[field] || (field === 'password' && touched.confirmPassword)) {
      const validation = validateRegisterForm(nextValues);
      setErrors((prev) => ({
        ...prev,
        [field]: validation[field],
        ...(field === 'password' && touched.confirmPassword
          ? { confirmPassword: validation.confirmPassword }
          : {}),
      }));
    }
  };

  const handleBlur = (field: keyof RegisterFormValues) => {
    setTouched((prev) => ({ ...prev, [field]: true }));
    const validation = validateRegisterForm(values);
    setErrors((prev) => ({ ...prev, [field]: validation[field] }));
  };

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setSubmitError(null);

    const validationErrors = validateRegisterForm(values);
    setErrors(validationErrors);
    setTouched({
      username: true,
      email: true,
      password: true,
      confirmPassword: true,
    });

    if (Object.keys(validationErrors).length > 0) {
      return;
    }

    setIsSubmitting(true);
    try {
      const createdUser = await register({
        username: values.username,
        email: values.email,
        password: values.password,
      });
      setValues(INITIAL_VALUES);
      setErrors({});
      setTouched({});
      onRegistered(createdUser.email);
    } catch (error) {
      const parsed = extractApiError(error);
      if (Object.keys(parsed.fieldErrors).length > 0) {
        setErrors((prev) => ({
          ...prev,
          username: parsed.fieldErrors.username ?? prev.username,
          email: parsed.fieldErrors.email ?? prev.email,
          password: parsed.fieldErrors.password ?? prev.password,
        }));
      }
      if (parsed.status === 409) {
        setErrors((prev) => ({ ...prev, email: parsed.message }));
      }
      setSubmitError(parsed.message);
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <form className="auth-form" onSubmit={handleSubmit} noValidate>
      <div className="form-header">
        <h2 className="form-title">Create your account</h2>
        <p className="form-subtitle">Start automating code reviews in seconds.</p>
      </div>

      {submitError && (
        <div className="alert alert-error" role="alert">
          <AlertCircle size={18} aria-hidden="true" />
          <span>{submitError}</span>
        </div>
      )}

      <div className="field-group">
        <label className="field-label" htmlFor="signup-username">
          Username
        </label>
        <div className={`input-wrapper ${errors.username ? 'input-error' : ''}`}>
          <UserIcon className="input-icon" size={17} aria-hidden="true" />
          <input
            id="signup-username"
            name="username"
            type="text"
            value={values.username}
            onChange={handleChange}
            onBlur={() => handleBlur('username')}
            placeholder="e.g. alex_dev"
            autoComplete="username"
            disabled={isSubmitting}
            aria-invalid={Boolean(errors.username)}
            aria-describedby={errors.username ? 'signup-username-error' : undefined}
            className="text-input"
          />
        </div>
        {errors.username && (
          <p id="signup-username-error" className="field-error" role="alert">
            {errors.username}
          </p>
        )}
      </div>

      <div className="field-group">
        <label className="field-label" htmlFor="signup-email">
          Email address
        </label>
        <div className={`input-wrapper ${errors.email ? 'input-error' : ''}`}>
          <Mail className="input-icon" size={17} aria-hidden="true" />
          <input
            id="signup-email"
            name="email"
            type="email"
            value={values.email}
            onChange={handleChange}
            onBlur={() => handleBlur('email')}
            placeholder="you@company.com"
            autoComplete="email"
            disabled={isSubmitting}
            aria-invalid={Boolean(errors.email)}
            aria-describedby={errors.email ? 'signup-email-error' : undefined}
            className="text-input"
          />
        </div>
        {errors.email && (
          <p id="signup-email-error" className="field-error" role="alert">
            {errors.email}
          </p>
        )}
      </div>

      <div className="password-block">
        <PasswordField
          id="signup-password"
          name="password"
          label="Password"
          value={values.password}
          onChange={handleChange}
          onBlur={() => handleBlur('password')}
          placeholder="Create a strong password"
          autoComplete="new-password"
          error={errors.password}
          disabled={isSubmitting}
        />

        {values.password.length > 0 && (
          <div className="password-strength" aria-live="polite">
            <div className="strength-bars">
              {[1, 2, 3, 4].map((level) => (
                <span
                  key={level}
                  className={`strength-bar ${
                    level <= passwordStrength.score
                      ? `strength-level-${passwordStrength.score}`
                      : ''
                  }`}
                />
              ))}
              <span className="strength-label">{passwordStrength.label}</span>
            </div>
            <ul className="password-rules">
              <li className={passwordRules.minLength ? 'rule-met' : ''}>
                <Check size={12} aria-hidden="true" /> 8+ characters
              </li>
              <li className={passwordRules.hasUpper ? 'rule-met' : ''}>
                <Check size={12} aria-hidden="true" /> Uppercase
              </li>
              <li className={passwordRules.hasLower ? 'rule-met' : ''}>
                <Check size={12} aria-hidden="true" /> Lowercase
              </li>
              <li className={passwordRules.hasNumber ? 'rule-met' : ''}>
                <Check size={12} aria-hidden="true" /> Number
              </li>
            </ul>
          </div>
        )}
      </div>

      <PasswordField
        id="signup-confirm-password"
        name="confirmPassword"
        label="Confirm password"
        value={values.confirmPassword}
        onChange={handleChange}
        onBlur={() => handleBlur('confirmPassword')}
        placeholder="Re-enter your password"
        autoComplete="new-password"
        error={errors.confirmPassword}
        disabled={isSubmitting}
      />

      <button type="submit" className="submit-button" disabled={isSubmitting}>
        {isSubmitting ? (
          <>
            <Loader2 className="spinner" size={18} aria-hidden="true" />
            <span>Creating account...</span>
          </>
        ) : (
          <>
            <UserPlus size={18} aria-hidden="true" />
            <span>Create Account</span>
          </>
        )}
      </button>

      <p className="switch-prompt">
        Already have an account?{' '}
        <button
          type="button"
          className="switch-link"
          onClick={onSwitchToLogin}
          disabled={isSubmitting}
        >
          Login
        </button>
      </p>
    </form>
  );
}
