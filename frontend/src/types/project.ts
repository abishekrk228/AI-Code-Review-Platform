export interface ProjectResponse {
  id: number;
  name: string;
  description: string | null;
  language: string | null;
  framework: string | null;
  projectType: string | null;
  createdAt: string;
  updatedAt: string;
}

export type Project = ProjectResponse;

export interface ProjectRequest {
  name: string;
  description?: string | null;
  language?: string | null;
  framework?: string | null;
  projectType?: string | null;
}

export interface ProjectFilterParams {
  language?: string;
  projectType?: string;
}
