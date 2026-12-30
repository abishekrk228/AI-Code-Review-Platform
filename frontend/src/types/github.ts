export interface GitHubInstallUrlResponse {
  installUrl: string;
  expiresAt: string;
}

export interface CompleteGitHubInstallRequest {
  installationId: number;
  state: string;
}

export interface GitHubInstallationResponse {
  id: number;
  installationId: number;
  accountLogin: string;
  accountType: string | null;
  repositorySelection: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface GitHubRepoSummary {
  githubRepoId: number;
  name: string;
  fullName: string;
  description: string | null;
  language: string | null;
  defaultBranch: string | null;
  isPrivate: boolean;
  htmlUrl: string;
  ownerLogin: string | null;
}

export interface GitHubRepoPageResponse {
  totalCount: number;
  page: number;
  perPage: number;
  repositories: GitHubRepoSummary[];
}

export interface LinkRepositoryRequest {
  installationId: number;
  githubRepoId: number;
}

export interface LinkedRepositoryResponse {
  id: number;
  projectId: number;
  installationId: number;
  githubRepoId: number;
  repoName: string;
  repoFullName: string;
  description: string | null;
  defaultBranch: string | null;
  isPrivate: boolean;
  htmlUrl: string;
  language: string | null;
  linkedAt: string;
  updatedAt: string;
}
