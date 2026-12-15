import type {
  AdminUser, AiQuota, AiRun, Bounty, Course, CourseBudget, CourseMaterial, CourseMember, CourseRole, LeaderboardEntry, Me, Notification, Page, QuestionDetail,
  QuestionSummary, ReputationLedgerEntry, ReputationProfile, ReviewAction, ReviewResult, ReviewTask, ReviewTaskDetail,
  SearchResult, UserProfile,
} from './types';

/** 后端以 RFC 9457 Problem Details 返回错误，这里统一转成带业务码的异常。 */
export class ApiError extends Error {
  constructor(readonly status: number, readonly code: string, message: string, readonly fieldErrors: Record<string, string> = {}) {
    super(message);
    this.name = 'ApiError';
  }
}

export class NetworkError extends Error {
  constructor(message: string, readonly timedOut = false) {
    super(message);
    this.name = 'NetworkError';
  }
}

function cookie(name: string): string | undefined {
  return document.cookie.split('; ').find((c) => c.startsWith(`${name}=`))?.split('=')[1];
}

async function request<T>(method: string, path: string, body?: unknown, signal?: AbortSignal): Promise<T> {
  const headers: Record<string, string> = {};
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (method !== 'GET') {
    // CSRF 双提交：从 XSRF-TOKEN Cookie 取出 token 放进请求头
    let token = cookie('XSRF-TOKEN');
    if (!token) {
      await fetch('/api/v1/auth/csrf', { credentials: 'include' });
      token = cookie('XSRF-TOKEN');
    }
    if (token) headers['X-XSRF-TOKEN'] = decodeURIComponent(token);
  }
  const controller = new AbortController();
  const abort = () => controller.abort();
  signal?.addEventListener('abort', abort, { once: true });
  const timeout = window.setTimeout(abort, 15_000);
  if (signal?.aborted) abort();
  let res: Response;
  try {
    res = await fetch(`/api${path}`, {
      method, headers, credentials: 'include', signal: controller.signal,
      body: body === undefined ? undefined : JSON.stringify(body),
    });
  } catch (error) {
    if (signal?.aborted) throw error;
    const timedOut = controller.signal.aborted;
    throw new NetworkError(timedOut ? '请求超时，请确认操作结果后再重试' : '网络连接失败，请检查网络后重试', timedOut);
  } finally {
    window.clearTimeout(timeout);
    signal?.removeEventListener('abort', abort);
  }
  if (res.status === 204) return undefined as T;
  const text = await res.text();
  let data: Record<string, unknown> | undefined;
  if (text) {
    try {
      data = JSON.parse(text) as Record<string, unknown>;
    } catch {
      if (res.ok) throw new ApiError(res.status, 'SYS-INVALID-RESPONSE', '服务器返回了无法识别的响应');
    }
  }
  if (!res.ok) {
    if (res.status === 401) window.dispatchEvent(new Event('auth:unauthorized'));
    const errors = Array.isArray(data?.errors) ? data.errors : [];
    const fieldErrors = Object.fromEntries(errors.flatMap((item) => {
      if (!item || typeof item !== 'object') return [];
      const entry = item as Record<string, unknown>;
      return typeof entry.field === 'string' && typeof entry.message === 'string' ? [[entry.field, entry.message]] : [];
    }));
    throw new ApiError(
      res.status,
      typeof data?.code === 'string' ? data.code : 'SYS-000',
      typeof data?.detail === 'string' ? data.detail : statusMessage(res.status),
      fieldErrors,
    );
  }
  return data as T;
}

function statusMessage(status: number) {
  if (status === 401) return '登录已失效，请重新登录';
  if (status === 403) return '你没有权限执行此操作';
  if (status === 404) return '请求的内容不存在或已不可用';
  if (status === 409) return '内容状态已变化，请刷新后重试';
  if (status === 429) return '操作过于频繁，请稍后重试';
  return '请求失败，请稍后重试';
}

const get = <T>(path: string, signal?: AbortSignal) => request<T>('GET', path, undefined, signal);

/** multipart 上传：同样走 CSRF 双提交，但不设置 JSON Content-Type（交给浏览器加 boundary）。 */
async function upload<T>(path: string, form: FormData): Promise<T> {
  const headers: Record<string, string> = {};
  let token = cookie('XSRF-TOKEN');
  if (!token) {
    await fetch('/api/v1/auth/csrf', { credentials: 'include' });
    token = cookie('XSRF-TOKEN');
  }
  if (token) headers['X-XSRF-TOKEN'] = decodeURIComponent(token);
  const controller = new AbortController();
  const timeout = window.setTimeout(() => controller.abort(), 30_000);
  let res: Response;
  try {
    res = await fetch(`/api${path}`, {
      method: 'POST', headers, credentials: 'include', body: form, signal: controller.signal,
    });
  } catch (error) {
    if (controller.signal.aborted) throw new NetworkError('上传超时，请检查网络后重试', true);
    throw new NetworkError('网络连接失败，请检查网络后重试');
  } finally {
    window.clearTimeout(timeout);
  }
  const text = await res.text();
  let data: Record<string, unknown> | undefined;
  if (text) {
    try { data = JSON.parse(text) as Record<string, unknown>; } catch { /* 非 JSON 响应保留空数据 */ }
  }
  if (!res.ok) {
    if (res.status === 401) window.dispatchEvent(new Event('auth:unauthorized'));
    throw new ApiError(res.status,
      typeof data?.code === 'string' ? data.code : 'SYS-000',
      typeof data?.detail === 'string' ? data.detail : statusMessage(res.status));
  }
  return (data ?? {}) as T;
}

export const api = {
  csrf: () => get<{ token: string }>('/v1/auth/csrf'),
  register: (body: Record<string, string>) => request<{ id: number }>('POST', '/v1/auth/register', body),
  login: (username: string, password: string) => request<Me>('POST', '/v1/auth/login', { username, password }),
  logout: () => request<void>('POST', '/v1/auth/logout'),
  me: () => get<Me>('/v1/auth/me'),

  courses: () => get<Course[]>('/v1/courses'),
  myCourses: () => get<Course[]>('/v1/courses/mine'),
  createCourse: (body: { code: string; name: string; term: string }) =>
    request<{ id: number }>('POST', '/v1/courses', body),
  joinCourse: (courseId: number) => request<void>('POST', `/v1/courses/${courseId}/join`),
  courseMembers: (courseId: number) => get<CourseMember[]>(`/v1/courses/${courseId}/members`),
  assignCourseRole: (courseId: number, userId: number, role: CourseRole) =>
    request<void>('PUT', `/v1/courses/${courseId}/members/${userId}`, { role }),

  questions: (page = 1, courseId?: number, size = 20, signal?: AbortSignal) => {
    const params = new URLSearchParams({ page: String(page), size: String(size) });
    if (courseId !== undefined) params.set('courseId', String(courseId));
    return get<Page<QuestionSummary>>(`/v1/questions?${params}`, signal);
  },
  question: (id: number, signal?: AbortSignal) => get<QuestionDetail>(`/v1/questions/${id}`, signal),
  ask: (body: { courseId?: number; title: string; body: string; tags: string[] }) =>
    request<{ id: number }>('POST', '/v1/questions', body),
  updateQuestion: (id: number, body: { title: string; body: string; tags: string[] }) => request<void>('PUT', `/v1/questions/${id}`, body),
  deleteQuestion: (id: number) => request<void>('DELETE', `/v1/questions/${id}`),
  answer: (questionId: number, body: string) =>
    request<{ id: number }>('POST', `/v1/questions/${questionId}/answers`, { body }),
  updateAnswer: (answerId: number, body: string) => request<void>('PUT', `/v1/answers/${answerId}`, { body }),
  deleteAnswer: (answerId: number) => request<void>('DELETE', `/v1/answers/${answerId}`),
  accept: (questionId: number, answerId: number) =>
    request<void>('PUT', `/v1/questions/${questionId}/accepted-answer`, { answerId }),
  unaccept: (questionId: number) => request<void>('DELETE', `/v1/questions/${questionId}/accepted-answer`),
  reviewAcceptance: (questionId: number, expectedVersion: number, reason: string) =>
    request<{ id: number }>('POST', `/v1/questions/${questionId}/acceptance-reviews`, { expectedVersion, reason }),
  endorse: (answerId: number) => request<void>('POST', `/v1/answers/${answerId}/endorsement`, {}),
  revokeEndorsement: (answerId: number, reason: string) =>
    request<void>('DELETE', `/v1/answers/${answerId}/endorsement`, { reason }),
  vote: (targetType: 'QUESTION' | 'ANSWER', targetId: number, value: number) =>
    request<{ myVote: number; scoreDelta: number }>('PUT', '/v1/votes', { targetType, targetId, value }),
  comment: (targetType: 'QUESTION' | 'ANSWER', targetId: number, body: string, parentId?: number) =>
    request<{ id: number }>('POST', '/v1/comments', { targetType, targetId, body, parentId }),

  search: (q: string, params: { courseId?: number; tag?: string; sort?: string; unanswered?: boolean; bounty?: boolean; page?: number; size?: number; signal?: AbortSignal } = {}) => {
    const search = new URLSearchParams({ q, page: String(params.page ?? 1), size: String(params.size ?? 20) });
    if (params.courseId !== undefined) search.set('courseId', String(params.courseId));
    if (params.tag) search.set('tag', params.tag);
    if (params.sort) search.set('sort', params.sort);
    if (params.unanswered) search.set('unanswered', 'true');
    if (params.bounty) search.set('bounty', 'true');
    return get<Page<SearchResult>>(`/v1/search/questions?${search}`, params.signal);
  },
  related: (questionId: number) =>
    get<{ id: number; title: string; answerCount: number; accepted: boolean }[]>(`/v1/questions/${questionId}/related`),
  popularTags: () => get<{ name: string; questionCount: number }[]>('/v1/tags/popular?limit=15'),

  leaderboard: (period: string) => get<LeaderboardEntry[]>(`/v1/leaderboard?period=${period}`),
  userProfile: (userId: number) => get<UserProfile>(`/v1/users/${userId}/profile`),
  reputation: (userId: number) => get<ReputationProfile>(`/v1/users/${userId}/reputation`),
  reputationLedger: (userId: number, page = 1, size = 20) =>
    get<Page<ReputationLedgerEntry>>(`/v1/users/${userId}/reputation/ledger?page=${page}&size=${size}`),
  getBounty: (questionId: number) => get<Bounty | undefined>(`/v1/questions/${questionId}/bounty`),
  bounty: (questionId: number, points: number, days: number) =>
    request<{ id: number }>('POST', `/v1/questions/${questionId}/bounty`, { points, days }),

  notifications: (page = 1, size = 20) => get<Page<Notification>>(`/v1/notifications?page=${page}&size=${size}`),
  unreadCount: () => get<{ count: number }>('/v1/notifications/unread-count'),
  readNotification: (notificationId: number) => request<void>('POST', `/v1/notifications/${notificationId}/read`),
  readAll: () => request<{ updated: number }>('POST', '/v1/notifications/read-all', {}),

  adminUsers: (verified: boolean, page = 1, size = 20) =>
    get<Page<AdminUser>>(`/v1/admin/users?verified=${verified}&page=${page}&size=${size}`),
  createStaff: (body: { username: string; displayName: string; email: string; password: string; role: 'TA' | 'TEACHER'; college?: string }) =>
    request<{ id: number }>('POST', '/v1/admin/users', body),
  verifyUser: (userId: number) => request<void>('POST', `/v1/admin/users/${userId}/verify`),
  courseMaterials: (courseId: number, page = 1, size = 20) =>
    get<Page<CourseMaterial>>(`/v1/courses/${courseId}/materials?page=${page}&size=${size}`),
  uploadMaterial: (courseId: number, file: File, title: string) => {
    const form = new FormData();
    form.append('file', file);
    form.append('title', title);
    return upload<{ id: number; title: string; status: string }>(`/v1/courses/${courseId}/materials/upload`, form);
  },
  publishMaterial: (materialId: number) => request<void>('POST', `/v1/materials/${materialId}/publish`),
  disableMaterial: (materialId: number) => request<void>('POST', `/v1/materials/${materialId}/disable`),
  courseBudget: (courseId: number) => get<CourseBudget>(`/v1/courses/${courseId}/points-budget`),
  adjustCourseBudget: (courseId: number, delta: number, reason: string, commandId: string) =>
    request<{ courseId: number }>('POST', `/v1/admin/courses/${courseId}/budget-adjustments`, { delta, reason, commandId }),

  // AI 生成：发起 → 轮询状态；结果不进回答，先落教师审核队列
  aiRunQuota: (questionId: number, signal?: AbortSignal) => get<AiQuota>(`/v1/questions/${questionId}/ai-runs/quota`, signal),
  startAiRun: (questionId: number) => request<AiRun>('POST', `/v1/questions/${questionId}/ai-runs`, {}),
  aiRun: (runId: number, signal?: AbortSignal) => get<AiRun>(`/v1/ai-runs/${runId}`, signal),

  // 教师审核队列
  reviewQueue: (courseId: number, params: { status?: string; reason?: string; minPriority?: number; waitingHours?: number; page?: number; size?: number } = {}, signal?: AbortSignal) => {
    const query = new URLSearchParams({ page: String(params.page ?? 1), size: String(params.size ?? 20) });
    if (params.status) query.set('status', params.status);
    if (params.reason) query.set('reason', params.reason);
    if (params.minPriority !== undefined) query.set('minPriority', String(params.minPriority));
    if (params.waitingHours !== undefined) query.set('waitingHours', String(params.waitingHours));
    return get<Page<ReviewTask>>(`/v1/courses/${courseId}/review-tasks?${query}`, signal);
  },
  reviewTask: (taskId: number, signal?: AbortSignal) => get<ReviewTaskDetail>(`/v1/review-tasks/${taskId}`, signal),
  claimReviewTask: (taskId: number, expectedVersion: number) =>
    request<ReviewTask>('POST', `/v1/review-tasks/${taskId}/claim`, { expectedVersion }),
  actOnReviewTask: (taskId: number, action: ReviewAction, expectedVersion: number, revisedContent?: string, comment?: string) =>
    request<ReviewResult>('POST', `/v1/review-tasks/${taskId}/actions`, { action, expectedVersion, revisedContent, comment }),
  requestReviewInfo: (taskId: number, expectedVersion: number, comment: string) =>
    request<ReviewResult>('POST', `/v1/review-tasks/${taskId}/request-info`, { expectedVersion, comment }),
  reopenReviewTask: (taskId: number, expectedVersion: number) =>
    request<ReviewResult>('POST', `/v1/review-tasks/${taskId}/reopen`, { expectedVersion }),
};
