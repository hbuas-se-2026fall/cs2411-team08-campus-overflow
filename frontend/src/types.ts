export type Role = 'STUDENT' | 'TA' | 'TEACHER' | 'ADMIN';

export interface Author { id: number; displayName: string; role: string; verified: boolean }
export interface Page<T> { items: T[]; total: number; page: number; size: number }

export interface Me {
  id: number; username: string; displayName: string; email: string; role: Role;
  verified: boolean; college?: string; className?: string;
  courses: Course[];
}

export type CourseRole = 'STUDENT' | 'TA' | 'TEACHER';

export interface Course {
  id: number; code: string; name: string; term: string; teacherId: number;
  teacherName: string; myRole: CourseRole | null; status?: 'OPEN' | 'ARCHIVED';
}

export interface CourseMember { userId: number; displayName: string; role: CourseRole }

export interface QuestionSummary {
  id: number; title: string; excerpt: string; tags: string[]; courseId?: number;
  author: Author; score: number; answerCount: number; viewCount: number; accepted: boolean; createdAt: string;
}

export interface Comment { id: number; author: Author; parentId?: number; body: string; createdAt: string }

export interface Answer {
  id: number; body: string; bodyHtml: string; author: Author; score: number; accepted: boolean;
  source?: 'HUMAN' | 'AI' | 'AI_ASSISTED'; canDelete?: boolean;
  endorsedBy?: Author; myVote: number; canEdit: boolean; createdAt: string; updatedAt?: string; comments: Comment[];
}

export interface QuestionDetail {
  id: number; title: string; body: string; bodyHtml: string; tags: string[];
  course?: { id: number; code: string; name: string };
  author: Author; score: number; answerCount: number; viewCount: number; acceptedAnswerId?: number;
  myVote: number; createdAt: string;
  permissions: { canEdit: boolean; canDelete: boolean; canAccept: boolean; canManage: boolean };
  status?: string; canReview?: boolean; canEndorse?: boolean; version?: number;
  comments: Comment[]; answers: Answer[];
}

export interface SearchResult extends QuestionSummary { bountyOpen: boolean }
export interface LeaderboardEntry { rank: number; userId: number; displayName: string; verified: boolean; score: number }
export interface Notification { id: number; type: string; title: string; link: string; read: boolean; accessible: boolean; createdAt: string }
export interface AdminUser { id: number; maskedUsername: string; displayName: string; role: Role; verified: boolean; college?: string; className?: string; createdAt: string }
export interface CourseMaterial { id: number; courseId: number; title: string; contentType: string; status: string; uploaderId: number; createdAt: string }
export interface CourseBudget { courseId: number; courseName: string; availablePoints: number; frozenPoints: number; totalPoints: number; recentAdjustments: { id: number; delta: number; source: string; operatorId: number; reason: string; createdAt: string }[] }
export interface ReputationProfile {
  userId: number; displayName: string; reputation: number; availablePoints?: number; frozenPoints?: number;
  badges: { code: string; name: string; description: string; awardedAt: string }[];
}

export interface UserProfile {
  id: number; displayName: string; role: Role; verified: boolean; college?: string; createdAt: string;
  self?: { username: string; email: string; className?: string };
}

export interface ReputationLedgerEntry {
  id: number; reason: string; reasonLabel: string; delta: number; refType: string; refId: number; createdAt: string;
}

export interface Bounty {
  id: number; questionId: number; sponsorId: number; sponsorName: string; points: number; status: string;
  createdAt: string; expiresAt: string; winnerId?: number; answerId?: number;
}

/** AI 生成任务（B10/B14）：发起是异步的，结果先进审核队列，审核通过才发布成回答。 */
/** AI 生成计费额度：每个问题前 3 次免费，之后每次 5 积分。 */
export interface AiQuota {
  questionId: number;
  usedAttempts: number;
  freeRemaining: number;
  nextCost: number;
  pointsBalance: number;
}

export type AiRunStatus = 'QUEUED' | 'RUNNING' | 'SUCCEEDED' | 'INSUFFICIENT_EVIDENCE' | 'FAILED' | 'CANCELLED';

export interface AiRun {
  id: number; questionId: number; questionVersion: number; courseId: number; requesterId: number;
  status: AiRunStatus; idempotencyKey: string; createdAt: string;
}

export type ReviewTaskStatus = 'OPEN' | 'IN_PROGRESS' | 'WAITING_INFO' | 'RESOLVED' | 'DISMISSED';
export type ReviewTaskReason = 'AI_DRAFT' | 'INSUFFICIENT_EVIDENCE' | 'AI_FEEDBACK' | 'SOURCE_INVALID' | 'REPORT';

export interface ReviewTask {
  id: number; courseId: number; questionId: number; draftId?: number; runId?: number;
  sourceType?: string; sourceId?: number; reason: ReviewTaskReason; priority: number;
  status: ReviewTaskStatus; assigneeId?: number; version: number; comment?: string;
  createdAt: string; updatedAt: string; resolvedAt?: string;
}

/** 审核详情：任务本体 + 草稿正文/引用/证据版本（无草稿的任务这几项为空）。 */
export interface ReviewTaskDetail {
  task: ReviewTask; draftContent?: string; citationsJson?: string; evidenceVersion?: string; draftStatus?: string;
}

export type ReviewAction = 'APPROVE' | 'EDIT_AND_APPROVE' | 'REJECT'
  | 'HIDE' | 'RESTORE' | 'MODERATE_KEEP';

export interface ReviewResult { taskId: number; status: ReviewTaskStatus; version: number; publishedAnswerId?: number }
