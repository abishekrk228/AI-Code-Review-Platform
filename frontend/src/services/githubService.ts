import type {
  CompleteGitHubInstallRequest,
  GitHubInstallUrlResponse,
  GitHubInstallationResponse,
  GitHubRepoPageResponse,
  LinkRepositoryRequest,
  LinkedRepositoryResponse,
} from '../types/github';
import { apiClient, extractApiError } from './api';

export { extractApiError };

export const githubService = {
  async getInstallUrl(): Promise<GitHubInstallUrlResponse> {
    const { data } = await apiClient.get<GitHubInstallUrlResponse>('/github/install-url');
    return data;
  },

  async completeInstallation(
    payload: CompleteGitHubInstallRequest
  ): Promise<GitHubInstallationResponse> {
    const { data } = await apiClient.post<GitHubInstallationResponse>(
      '/github/installations/complete',
      payload
    );
    return data;
  },

  async listInstallations(): Promise<GitHubInstallationResponse[]> {
    const { data } = await apiClient.get<GitHubInstallationResponse[]>('/github/installations');
    return data;
  },

  async disconnectInstallation(installationId: number): Promise<void> {
    await apiClient.delete(`/github/installations/${installationId}`);
  },

  async listInstallationRepositories(
    installationId: number,
    page = 1,
    perPage = 30
  ): Promise<GitHubRepoPageResponse> {
    const { data } = await apiClient.get<GitHubRepoPageResponse>(
      `/github/installations/${installationId}/repositories`,
      { params: { page, perPage } }
    );
    return data;
  },

  async getLinkedRepository(projectId: number): Promise<LinkedRepositoryResponse> {
    const { data } = await apiClient.get<LinkedRepositoryResponse>(
      `/projects/${projectId}/github-repository`
    );
    return data;
  },

  async linkRepository(
    projectId: number,
    payload: LinkRepositoryRequest
  ): Promise<LinkedRepositoryResponse> {
    const { data } = await apiClient.post<LinkedRepositoryResponse>(
      `/projects/${projectId}/github-repository`,
      payload
    );
    return data;
  },

  async unlinkRepository(projectId: number): Promise<void> {
    await apiClient.delete(`/projects/${projectId}/github-repository`);
  },
};
