export type RepoSyncState = 'IDLE' | 'RUNNING' | 'COMPLETED' | 'FAILED'

export interface RepoSummary {
  id: string
  githubRepoId: number
  owner: string
  name: string
  fullName: string
  description: string | null
  htmlUrl: string
  isPrivate: boolean
  isFork: boolean
  isArchived: boolean
  visibility: string
  defaultBranch: string | null
  headCommitSha: string | null
  shortCommitSha: string | null
  primaryLanguage: string | null
  stargazersCount: number
  forksCount: number
  diskUsageKb: number
  pushedAt: string | null
  githubUpdatedAt: string | null
  lastSyncedAt: string
  changed: boolean
}

export interface RepoSyncStatus {
  state: RepoSyncState
  totalExpected: number
  processed: number
  created: number
  updated: number
  unchanged: number
  removed: number
  startedAt: string | null
  completedAt: string | null
  durationMs: number | null
  errorMessage: string | null
}
