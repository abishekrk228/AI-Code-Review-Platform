import type {
  ProjectFilterParams,
  ProjectRequest,
  ProjectResponse,
} from '../types/project';
import { apiClient, extractApiError } from './api';

export { extractApiError };

function buildFilterParams(filters?: ProjectFilterParams): ProjectFilterParams | undefined {
  if (!filters) {
    return undefined;
  }

  const params: ProjectFilterParams = {};
  const language = filters.language?.trim();
  const projectType = filters.projectType?.trim();

  if (language) {
    params.language = language;
  }
  if (projectType) {
    params.projectType = projectType;
  }

  return Object.keys(params).length > 0 ? params : undefined;
}

export const projectService = {
  async createProject(payload: ProjectRequest): Promise<ProjectResponse> {
    const { data } = await apiClient.post<ProjectResponse>('/projects', payload);
    return data;
  },

  async getAllProjects(): Promise<ProjectResponse[]> {
    const { data } = await apiClient.get<ProjectResponse[]>('/projects');
    return data;
  },

  async getProjectById(id: number): Promise<ProjectResponse> {
    const { data } = await apiClient.get<ProjectResponse>(`/projects/${id}`);
    return data;
  },

  async updateProject(id: number, payload: ProjectRequest): Promise<ProjectResponse> {
    const { data } = await apiClient.put<ProjectResponse>(`/projects/${id}`, payload);
    return data;
  },

  async deleteProject(id: number): Promise<void> {
    await apiClient.delete(`/projects/${id}`);
  },

  async searchProjects(name?: string): Promise<ProjectResponse[]> {
    const trimmedName = name?.trim();
    const { data } = await apiClient.get<ProjectResponse[]>('/projects/search', {
      params: trimmedName ? { name: trimmedName } : undefined,
    });
    return data;
  },

  async filterProjects(filters?: ProjectFilterParams): Promise<ProjectResponse[]> {
    const { data } = await apiClient.get<ProjectResponse[]>('/projects/filter', {
      params: buildFilterParams(filters),
    });
    return data;
  },
};
