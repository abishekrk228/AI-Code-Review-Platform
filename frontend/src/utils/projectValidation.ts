import type { ProjectRequest } from '../types/project';

export interface ProjectFormValues {
  name: string;
  description: string;
  language: string;
  framework: string;
  projectType: string;
}

export type ProjectFieldErrors = Partial<Record<keyof ProjectFormValues, string>>;

export const PROJECT_FIELD_LIMITS = {
  name: 150,
  description: 5000,
  language: 50,
  framework: 100,
  projectType: 50,
} as const;

export const SUGGESTED_LANGUAGES = [
  'Java',
  'TypeScript',
  'JavaScript',
  'Python',
  'Go',
  'C#',
  'Rust',
  'Kotlin',
  'PHP',
] as const;

export const SUGGESTED_FRAMEWORKS = [
  'Spring Boot',
  'React',
  'Next.js',
  'Node.js',
  'Express',
  'FastAPI',
  'Django',
  'Angular',
  'Vue.js',
  '.NET',
] as const;

export const SUGGESTED_PROJECT_TYPES = [
  'Web',
  'Backend',
  'Frontend',
  'Full Stack',
  'API',
  'CLI',
  'Mobile',
  'Library',
  'Microservice',
] as const;

export const EMPTY_PROJECT_FORM: ProjectFormValues = {
  name: '',
  description: '',
  language: '',
  framework: '',
  projectType: '',
};

export function validateProjectForm(values: ProjectFormValues): ProjectFieldErrors {
  const errors: ProjectFieldErrors = {};
  const trimmedName = values.name.trim();

  if (!trimmedName) {
    errors.name = 'Project name is required.';
  } else if (trimmedName.length > PROJECT_FIELD_LIMITS.name) {
    errors.name = `Project name must not exceed ${PROJECT_FIELD_LIMITS.name} characters.`;
  }

  if (values.description.trim().length > PROJECT_FIELD_LIMITS.description) {
    errors.description = `Description must not exceed ${PROJECT_FIELD_LIMITS.description} characters.`;
  }

  if (values.language.trim().length > PROJECT_FIELD_LIMITS.language) {
    errors.language = `Language must not exceed ${PROJECT_FIELD_LIMITS.language} characters.`;
  }

  if (values.framework.trim().length > PROJECT_FIELD_LIMITS.framework) {
    errors.framework = `Framework must not exceed ${PROJECT_FIELD_LIMITS.framework} characters.`;
  }

  if (values.projectType.trim().length > PROJECT_FIELD_LIMITS.projectType) {
    errors.projectType = `Project type must not exceed ${PROJECT_FIELD_LIMITS.projectType} characters.`;
  }

  return errors;
}

export function toProjectRequest(values: ProjectFormValues): ProjectRequest {
  const trimOrNull = (val: string): string | null => {
    const trimmed = val.trim();
    return trimmed.length > 0 ? trimmed : null;
  };

  return {
    name: values.name.trim(),
    description: trimOrNull(values.description),
    language: trimOrNull(values.language),
    framework: trimOrNull(values.framework),
    projectType: trimOrNull(values.projectType),
  };
}

export function formatProjectDate(isoString: string | null | undefined, includeTime = false): string {
  if (!isoString) {
    return '—';
  }
  const parsed = new Date(isoString);
  if (Number.isNaN(parsed.getTime())) {
    return '—';
  }
  return new Intl.DateTimeFormat(undefined, {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
    ...(includeTime ? { hour: '2-digit', minute: '2-digit' } : {}),
  }).format(parsed);
}

export function getLanguageColor(language: string | null): string {
  const normalized = (language ?? '').trim().toLowerCase();
  switch (normalized) {
    case 'java':
      return '#f97316';
    case 'typescript':
      return '#3b82f6';
    case 'javascript':
      return '#eab308';
    case 'python':
      return '#22c55e';
    case 'go':
      return '#06b6d4';
    case 'c#':
      return '#a855f7';
    case 'rust':
      return '#f43f5e';
    case 'kotlin':
      return '#8b5cf6';
    default:
      return '#6366f1';
  }
}
