import ReactMarkdown from 'react-markdown';
import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api, ApiError } from '../api';
import { useAuth } from '../auth';
import { useCourse } from '../course';
import { EmptyState, LoadingState } from '../components/AsyncState';
import type { Course, Page, ReviewAction, ReviewTask, ReviewTaskDetail, ReviewTaskReason, ReviewTaskStatus } from '../types';

const REASON_LABELS: Record<ReviewTaskReason, string> = {
  AI_DRAFT: 'AI 草稿',
  INSUFFICIENT_EVIDENCE: '证据不足',
  AI_FEEDBACK: 'AI 反馈',
  SOURCE_INVALID: '来源失效',
  REPORT: '举报',
};

const STATUS_LABELS: Record<ReviewTaskStatus, string> = {
  OPEN: '待领取',
  IN_PROGRESS: '处理中',
  WAITING_INFO: '等待补充',
  RESOLVED: '已处理',
  DISMISSED: '已关闭',
};

const STATUS_OPTIONS: (ReviewTaskStatus | '')[] = ['', 'OPEN', 'IN_PROGRESS', 'WAITING_INFO', 'RESOLVED', 'DISMISSED'];
const REASON_OPTIONS: (ReviewTaskReason | '')[] = ['', 'AI_DRAFT', 'INSUFFICIENT_EVIDENCE', 'AI_FEEDBACK', 'SOURCE_INVALID', 'REPORT'];
const TERMINAL: ReviewTaskStatus[] = ['RESOLVED', 'DISMISSED'];

export function TeacherWorkspacePage() {
  const { courseId } = useParams();
  const { me } = useAuth();
  const { currentCourse, selectCourse } = useCourse();
  const id = courseId ? Number(courseId) : currentCourse?.id;
  const course = me?.courses.find((item) => item.id === id);
  const manageable = (me?.courses ?? []).filter((item) => item.myRole === 'TEACHER' || item.myRole === 'TA');
  const canReview = Boolean(me && (me.role === 'ADMIN' || course?.myRole === 'TEACHER' || course?.myRole === 'TA'));

  if (!me) return null;
  if (!course) {
    return <section>
      <div className="page-heading"><div><h1>教师 / 助教工作台</h1><p className="muted">选择要处理的课程审核队列</p></div></div>
      {me.role === 'ADMIN'
        ? <CoursePicker courses={me.courses} onPick={selectCourse} />
        : manageable.length === 0
          ? <div className="state state-error"><strong>无课程管理权限</strong><span>此工作台仅对本课程教师、授权助教和管理员开放。</span><Link to="/courses">返回我的课程</Link></div>
          : <CoursePicker courses={manageable} onPick={selectCourse} />}
    </section>;
  }
  if (!canReview) return <div className="state state-error"><strong>无课程管理权限</strong><span>此工作台仅对本课程教师、授权助教和管理员开放。</span><Link to="/courses">返回我的课程</Link></div>;
  return <Queue key={course.id} course={course} currentUserId={me.id} />;
}

function CoursePicker({ courses, onPick }: { courses: Course[]; onPick: (course: Course) => void }) {
  if (courses.length === 0) return <EmptyState title="暂无可管理的课程" />;
  return <ul className="plain">{courses.map((course) => <li key={course.id}>
    <button className="link" onClick={() => onPick(course)}>{course.code} · {course.name}</button>
    <span className="muted"> · {course.term}{course.myRole ? ` · ${course.myRole === 'TEACHER' ? '教师' : course.myRole === 'TA' ? '助教' : '学生'}` : ''}</span>
  </li>)}</ul>;
}

function Queue({ course, currentUserId }: { course: Course; currentUserId: number }) {
  const [status, setStatus] = useState<ReviewTaskStatus | ''>('OPEN');
  const [reason, setReason] = useState<ReviewTaskReason | ''>('');
  const [page, setPage] = useState(1);
  const [result, setResult] = useState<Page<ReviewTask> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState('');
  const pending = useRef(new Set<string>());
  const [detail, setDetail] = useState<ReviewTaskDetail | null>(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [detailError, setDetailError] = useState('');
  const [actionError, setActionError] = useState('');
  const [dialog, setDialog] = useState<{ kind: 'edit' | 'reject' | 'info'; text: string } | null>(null);

  const loadQueue = useCallback(async () => {
    setLoading(true);
    try {
      setResult(await api.reviewQueue(course.id, { status: status || undefined, reason: reason || undefined, page, size: 20 }));
      setError('');
    } catch (failure) {
      setError((failure as Error).message);
    } finally {
      setLoading(false);
    }
  }, [course.id, page, reason, status]);

  useEffect(() => { void loadQueue(); }, [loadQueue]);

  const loadDetail = useCallback(async (taskId: number) => {
    setDetailLoading(true); setDetailError('');
    try { setDetail(await api.reviewTask(taskId)); }
    catch (failure) { setDetailError((failure as Error).message); }
    finally { setDetailLoading(false); }
  }, []);

  const run = async (key: string, fn: () => Promise<unknown>) => {
    if (pending.current.has(key)) return;
    pending.current.add(key); setBusy(key); setError(''); setActionError('');
    try {
      await fn();
      await loadQueue();
      if (detail) await loadDetail(detail.task.id);
    } catch (failure) {
      const message = failure instanceof ApiError && failure.code === 'AI-4017'
        ? '任务已被其他人处理或版本已变化，已为你刷新。'
        : (failure as Error).message;
      setActionError(message);
      await loadQueue().catch(() => undefined);
      if (detail) await loadDetail(detail.task.id).catch(() => undefined);
    } finally {
      pending.current.delete(key); setBusy('');
    }
  };

  const claim = (task: ReviewTask) => run('claim-' + task.id, () => api.claimReviewTask(task.id, task.version));

  const act = (task: ReviewTask, action: ReviewAction, revisedContent?: string, comment?: string) =>
    run('act-' + task.id, () => api.actOnReviewTask(task.id, action, task.version, revisedContent, comment));

  const totalPages = Math.max(1, Math.ceil((result?.total ?? 0) / 20));

  return <section>
    <div className="page-heading"><div>
      <Link to={`/courses/${course.id}/questions`}>← {course.code} · {course.name}</Link>
      <h1>教师 / 助教工作台</h1>
      <p className="muted">课程审核队列 · 待领取、处理中与等待补充的任务；AI 草稿通过后才会发布成回答</p>
      <p><Link to={`/courses/${course.id}/materials`}>上传课程资料（Markdown / Word）→</Link></p>
    </div></div>

    <div className="toolbar">
      <label>状态<select value={status} onChange={(event) => { setStatus(event.target.value as ReviewTaskStatus | ''); setPage(1); }}>
        {STATUS_OPTIONS.map((option) => <option key={option || 'ALL'} value={option}>{option ? STATUS_LABELS[option] : '全部状态'}</option>)}
      </select></label>
      <label>原因<select value={reason} onChange={(event) => { setReason(event.target.value as ReviewTaskReason | ''); setPage(1); }}>
        {REASON_OPTIONS.map((option) => <option key={option || 'ALL'} value={option}>{option ? REASON_LABELS[option] : '全部原因'}</option>)}
      </select></label>
      <button disabled={loading} onClick={() => void loadQueue()}>刷新</button>
    </div>

    {error && <p className="error" role="alert">{error}</p>}
    {loading && !result ? <LoadingState label="正在加载审核队列" />
      : (result?.items.length ?? 0) === 0 ? <EmptyState title="当前筛选下没有审核任务"><span className="muted">学生发起 AI 生成、证据不足或举报处理会在这里出现。</span></EmptyState>
        : <>
          <div className="table-wrap"><table className="board">
            <thead><tr><th>任务</th><th>原因</th><th>优先级</th><th>状态</th><th>问题</th><th>领取人</th><th>创建时间</th><th>操作</th></tr></thead>
            <tbody>{result?.items.map((task) => <tr key={task.id}>
              <td>#{task.id}</td>
              <td>{REASON_LABELS[task.reason] ?? task.reason}</td>
              <td>{task.priority}</td>
              <td>{STATUS_LABELS[task.status] ?? task.status}</td>
              <td><Link to={`/questions/${task.questionId}`}>#{task.questionId}</Link></td>
              <td>{task.assigneeId ? (task.assigneeId === currentUserId ? '我' : `#${task.assigneeId}`) : <span className="muted">未领取</span>}</td>
              <td>{new Date(task.createdAt).toLocaleString('zh-CN')}</td>
              <td className="actions">
                <button disabled={detailLoading} onClick={() => { setDialog(null); setActionError(''); setDetail(null); void loadDetail(task.id); }}>查看</button>
                {task.status === 'OPEN' && <button disabled={busy === 'claim-' + task.id} onClick={() => void claim(task)}>{busy === 'claim-' + task.id ? '正在领取…' : '领取'}</button>}
              </td>
            </tr>)}</tbody>
          </table></div>
          <div className="pagination">
            <span className="muted">共 {result?.total ?? 0} 条 · 第 {page}/{totalPages} 页</span>
            <button disabled={page <= 1 || loading} onClick={() => setPage((value) => value - 1)}>上一页</button>
            <button disabled={page >= totalPages || loading} onClick={() => setPage((value) => value + 1)}>下一页</button>
          </div>
        </>}

    {(detail || detailLoading || detailError) && <div className="dialog-backdrop" role="presentation"><div className="dialog dialog-wide" role="dialog" aria-modal="true" aria-labelledby="review-title">
      <div className="dialog-heading"><h2 id="review-title">审核任务{detail ? ` #${detail.task.id}` : ''}</h2><button aria-label="关闭" onClick={() => { setDetail(null); setDetailError(''); setActionError(''); setDialog(null); }}>×</button></div>
      {detailLoading && !detail ? <LoadingState label="正在加载任务详情" />
        : detail ? <>
          <p className="muted">
            {REASON_LABELS[detail.task.reason] ?? detail.task.reason} · {STATUS_LABELS[detail.task.status] ?? detail.task.status} · 优先级 {detail.task.priority}
            {' · '}<Link to={`/questions/${detail.task.questionId}`}>查看问题</Link>
            {detail.task.assigneeId && ` · 领取人 #${detail.task.assigneeId}`}
          </p>
          {detail.task.comment && <p className="muted">处理意见：{detail.task.comment}</p>}
          {detail.draftContent
            ? <div className="body"><ReactMarkdown skipHtml>{detail.draftContent}</ReactMarkdown></div>
            : <p className="muted">该任务没有 AI 草稿正文（证据不足、举报或来源失效类任务只做关闭与留痕）。</p>}
          {detail.citationsJson && <p className="muted">引用证据：{formatCitations(detail.citationsJson)}{detail.evidenceVersion ? ` · 证据版本 ${detail.evidenceVersion}` : ''}</p>}
          {detailError && <p className="error" role="alert">{detailError}</p>}
          {actionError && <p className="error" role="alert">{actionError}</p>}

          {TERMINAL.includes(detail.task.status) ? <p className="muted">任务已处理完毕{detail.task.resolvedAt ? ` · ${new Date(detail.task.resolvedAt).toLocaleString('zh-CN')}` : ''}。</p>
            : detail.task.status === 'OPEN' ? <div className="dialog-actions">
              <button className="primary" disabled={busy.startsWith('claim-')} onClick={() => void claim(detail.task)}>{busy.startsWith('claim-') ? '正在领取…' : '领取任务'}</button>
            </div>
              : detail.task.assigneeId !== currentUserId ? <p className="muted">该任务已由其他教师领取，你无法处理；如需接手请联系管理员。</p>
                : <div className="dialog-actions">
                  {dialog?.kind === 'edit' ? <>
                    <label>修订后的正文<textarea aria-label="修订后的正文" rows={10} value={dialog.text} onChange={(event) => setDialog({ kind: 'edit', text: event.target.value })} /></label>
                    <p className="muted">正文没有改动时按「AI 参考」发布；改动过则由你署名，记为「AI 辅助」回答。</p>
                    <button onClick={() => setDialog(null)}>取消</button>
                    <button className="primary" disabled={!dialog.text.trim() || busy.startsWith('act-')} onClick={() => void act(detail.task, 'EDIT_AND_APPROVE', dialog.text.trim()).then(() => setDialog(null))}>发布修订稿</button>
                  </> : dialog?.kind === 'reject' ? <>
                    <label>驳回理由<textarea aria-label="驳回理由" rows={4} maxLength={2000} value={dialog.text} onChange={(event) => setDialog({ kind: 'reject', text: event.target.value })} /></label>
                    <button onClick={() => setDialog(null)}>取消</button>
                    <button className="primary" disabled={!dialog.text.trim() || busy.startsWith('act-')} onClick={() => void act(detail.task, 'REJECT', undefined, dialog.text.trim()).then(() => setDialog(null))}>确认驳回</button>
                  </> : dialog?.kind === 'info' ? <>
                    <label>需要补充的内容<textarea aria-label="需要补充的内容" rows={4} maxLength={2000} value={dialog.text} onChange={(event) => setDialog({ kind: 'info', text: event.target.value })} /></label>
                    <button onClick={() => setDialog(null)}>取消</button>
                    <button className="primary" disabled={!dialog.text.trim() || busy.startsWith('act-')} onClick={() => void run('act-' + detail.task.id, () => api.requestReviewInfo(detail.task.id, detail.task.version, dialog.text.trim())).then(() => setDialog(null))}>请求补充</button>
                  </> : detail.task.status === 'WAITING_INFO' ? <>
                    <button disabled={busy.startsWith('act-')} onClick={() => void run('act-' + detail.task.id, () => api.reopenReviewTask(detail.task.id, detail.task.version))}>补充到位，继续处理</button>
                  </> : <>
                    {detail.task.reason === 'AI_DRAFT'
                      ? <>
                        <button className="primary" disabled={busy.startsWith('act-')} onClick={() => {
                          if (!window.confirm('通过审核并发布为回答？发布后学生即可看到。')) return;
                          void act(detail.task, 'APPROVE');
                        }}>通过并发布</button>
                        <button disabled={busy.startsWith('act-')} onClick={() => setDialog({ kind: 'edit', text: detail.draftContent ?? '' })}>修正后通过</button>
                      </>
                      : <span className="muted">该任务不是 AI 草稿，只能驳回关闭并留痕。</span>}
                    <button disabled={busy.startsWith('act-')} onClick={() => setDialog({ kind: 'reject', text: '' })}>驳回</button>
                    <button disabled={busy.startsWith('act-')} onClick={() => setDialog({ kind: 'info', text: '' })}>请求补充</button>
                  </>}
                </div>}
        </> : <p className="error" role="alert">{detailError}</p>}
    </div></div>}
  </section>;
}

function formatCitations(raw: string) {
  try {
    const parsed: unknown = JSON.parse(raw);
    if (Array.isArray(parsed)) {
      const ids = parsed.filter((item): item is number => typeof item === 'number');
      return ids.length > 0 ? ids.map((item) => `#${item}`).join('、') : '无';
    }
  } catch { /* 非 JSON 时原样显示 */ }
  return raw;
}
