import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { ApiError, api } from '../api';
import { useAuth } from '../auth';
import { EmptyState, ErrorState, LoadingState } from '../components/AsyncState';
import type { AdminUser, Course, CourseBudget, Page } from '../types';

const labels = { STUDENT: '学生', TA: '助教', TEACHER: '教师', ADMIN: '管理员' };
const PAGE_SIZE = 20;

export function AdminPage() {
  const { me } = useAuth();
  const [verified, setVerified] = useState(false);
  const [page, setPage] = useState(1);
  const [result, setResult] = useState<Page<AdminUser> | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [createOpen, setCreateOpen] = useState(false);
  const [courses, setCourses] = useState<Course[]>([]);
  const [budgets, setBudgets] = useState<Record<number, CourseBudget>>({});
  const [courseError, setCourseError] = useState('');
  const [adjustCourse, setAdjustCourse] = useState<Course | null>(null);
  const [verifyBusy, setVerifyBusy] = useState<number | null>(null);
  const load = useCallback(async () => {
    setLoading(true);
    try { setResult(await api.adminUsers(verified, page, PAGE_SIZE)); setError(''); }
    catch (reason) { setError((reason as Error).message); }
    finally { setLoading(false); }
  }, [page, verified]);
  useEffect(() => { if (me?.role === 'ADMIN') void load(); }, [load, me?.role]);
  const loadCourses = useCallback(async () => {
    try {
      const values = await api.courses();
      setCourses(values);
      const loaded = await Promise.all(values.map(async (course) => {
        try { return [course.id, await api.courseBudget(course.id)] as const; }
        catch { return null; }
      }));
      setBudgets(Object.fromEntries(loaded.filter((entry): entry is readonly [number, CourseBudget] => entry !== null)));
      setCourseError('');
    } catch (reason) { setCourseError((reason as Error).message); }
  }, []);
  useEffect(() => { if (me?.role === 'ADMIN') void loadCourses(); }, [loadCourses, me?.role]);
  const verifyUser = async (user: AdminUser) => {
    if (user.verified || !window.confirm(`确认完成“${user.displayName}”的身份认证？`)) return;
    setVerifyBusy(user.id); setError('');
    try { await api.verifyUser(user.id); await load(); }
    catch (reason) { setError((reason as Error).message); }
    finally { setVerifyBusy(null); }
  };
  if (me?.role !== 'ADMIN') return <div className="state state-error"><strong>无管理员访问权限</strong><span>此页面仅限平台管理员访问。</span><Link to="/">返回问题列表</Link></div>;
  const totalPages = Math.max(1, Math.ceil((result?.total ?? 0) / PAGE_SIZE));
  return <section>
    <div className="page-heading"><div><h1>管理后台</h1><p className="muted">仅显示当前已有接口支持的操作。</p></div><button className="primary" onClick={() => setCreateOpen(true)}>创建教职工账号</button></div>
    <div className="panel"><strong>待后端接口支持</strong><p>用户搜索、需记录理由的角色调整、审计查询、举报工单处理和规则版本管理尚未接入。用户角色调整接口目前没有原因字段，故不提供该操作。</p></div>
    <section className="panel"><h2>课程管理与额度</h2>{courseError && <ErrorState message={courseError} onRetry={() => void loadCourses()} />}
      {courses.length === 0 ? !courseError && <p className="muted">暂无课程。</p> : <div className="table-wrap"><table className="board"><thead><tr><th>课程</th><th>学期</th><th>教师</th><th>状态</th><th>成员</th><th>额度可用 / 冻结 / 总额</th><th>操作</th></tr></thead><tbody>
        {courses.map((course) => { const budget = budgets[course.id]; return <tr key={course.id}><td>{course.code} · {course.name}</td><td>{course.term}</td><td>{course.teacherName}</td><td>{course.status === 'ARCHIVED' ? '已归档' : '开放'}</td><td><Link to={`/courses/${course.id}/members`}>查看成员</Link></td><td>{budget ? `${budget.availablePoints} / ${budget.frozenPoints} / ${budget.totalPoints}` : '额度不可用'}</td><td><button disabled={!budget} onClick={() => setAdjustCourse(course)}>调整额度</button></td></tr>; })}
      </tbody></table></div>}
      {courses.map((course) => {
        const budget = budgets[course.id];
        if (!budget) return null;
        return <details key={course.id}>
          <summary>{course.name} · 额度变更记录</summary>
          {budget.recentAdjustments.length === 0 ? <p className="muted">暂无额度变更记录。</p> :
            <div className="table-wrap"><table className="board">
              <thead><tr><th>时间</th><th>变更额度</th><th>操作者 ID</th><th>原因</th></tr></thead>
              <tbody>{budget.recentAdjustments.map((entry) => <tr key={entry.id}>
                <td>{new Date(entry.createdAt).toLocaleString('zh-CN')}</td>
                <td>{entry.delta > 0 ? `+${entry.delta}` : entry.delta}</td>
                <td>{entry.operatorId}</td><td>{entry.reason}</td>
              </tr>)}</tbody>
            </table></div>}
        </details>;
      })}
    </section>
    <div className="toolbar" role="group" aria-label="User verification filter">
      <button className={!verified ? 'active-vote' : ''} onClick={() => { setVerified(false); setPage(1); }}>未认证</button>
      <button className={verified ? 'active-vote' : ''} onClick={() => { setVerified(true); setPage(1); }}>已认证</button>
    </div>
    {error && <ErrorState message={error} onRetry={() => void load()} />}
    {loading ? <LoadingState label="正在加载用户" /> : (result?.items.length ?? 0) === 0 ? <EmptyState title="没有符合条件的用户" /> : <>
      <div className="table-wrap"><table className="board"><thead><tr><th>账号（脱敏）</th><th>姓名</th><th>平台角色</th><th>身份认证</th><th>学院 / 班级</th><th>创建时间</th><th>操作</th></tr></thead><tbody>
        {result?.items.map((user) => <tr key={user.id}><td>{user.maskedUsername}</td><td>{user.displayName}</td><td>{labels[user.role]}</td><td>{user.verified ? '已认证' : '未认证'}</td><td>{[user.college, user.className].filter(Boolean).join(' · ') || '—'}</td><td>{new Date(user.createdAt).toLocaleString('zh-CN')}</td><td><button disabled={user.verified || verifyBusy === user.id} onClick={() => void verifyUser(user)}>{verifyBusy === user.id ? '认证中…' : user.verified ? '已认证' : '完成身份认证'}</button></td></tr>)}
      </tbody></table></div>
      <div className="pagination"><span className="muted">共 {result?.total ?? 0} 人 · 第 {page}/{totalPages} 页</span><button disabled={page <= 1 || loading} onClick={() => setPage((value) => value - 1)}>上一页</button><button disabled={page >= totalPages || loading} onClick={() => setPage((value) => value + 1)}>下一页</button></div>
    </>}
    {createOpen && <CreateStaffDialog onClose={() => setCreateOpen(false)} onCreated={async () => { setCreateOpen(false); await load(); }} />}
    {adjustCourse && <BudgetAdjustmentDialog course={adjustCourse} onClose={() => setAdjustCourse(null)} onAdjusted={(budget) => { setBudgets((current) => ({ ...current, [adjustCourse.id]: budget })); setAdjustCourse(null); }} />}
  </section>;
}

function BudgetAdjustmentDialog({ course, onClose, onAdjusted }: { course: Course; onClose: () => void; onAdjusted: (budget: CourseBudget) => void }) {
  const [delta, setDelta] = useState('');
  const [reason, setReason] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const command = useRef<{ signature: string; id: string }>();
  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (busy) return;
    const amount = Number(delta);
    const description = reason.trim();
    if (!Number.isInteger(amount) || amount < -2147483648 || amount > 2147483647 || amount === 0 || !description) {
      setError('请输入有效的非零整数额度和调整原因。'); return;
    }
    if (!window.confirm(`确认调整“${course.name}”的额度 ${amount}？`)) return;
    const signature = JSON.stringify([amount, description]);
    if (command.current?.signature !== signature) command.current = { signature, id: crypto.randomUUID() };
    setBusy(true); setError('');
    let accepted = false;
    try {
      await api.adjustCourseBudget(course.id, amount, description, command.current.id);
      accepted = true;
      onAdjusted(await api.courseBudget(course.id));
    } catch (cause) { setError(accepted ? '额度已调整，刷新页面查看结果。' : (cause as Error).message); }
    finally { setBusy(false); }
  };
  return <div className="dialog-backdrop">
    <form className="dialog" role="dialog" aria-modal="true" aria-labelledby="budget-title" onSubmit={submit}>
      <h2 id="budget-title">调整课程额度 · {course.name}</h2>
      <label>额度增减<input type="number" step="1" required disabled={busy} value={delta} onChange={(event) => setDelta(event.target.value)} /></label>
      <label>调整原因<textarea required disabled={busy} value={reason} onChange={(event) => setReason(event.target.value)} /></label>
      {error && <p className="error" role="alert">{error}</p>}
      <div className="dialog-actions"><button type="button" disabled={busy} onClick={onClose}>关闭</button><button className="primary" disabled={busy}>{busy ? '正在提交…' : '确认调整'}</button></div>
    </form>
  </div>;
}

function CreateStaffDialog({ onClose, onCreated }: { onClose: () => void; onCreated: () => Promise<void> }) {
  const [form, setForm] = useState({ username: '', displayName: '', email: '', password: '', role: 'TEACHER' as 'TA' | 'TEACHER', college: '' });
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const submit = async (event: FormEvent) => {
    event.preventDefault(); setError(''); setFieldErrors({}); setSubmitting(true);
    try { await api.createStaff({ ...form, college: form.college || undefined }); await onCreated(); }
    catch (reason) { if (reason instanceof ApiError) setFieldErrors(reason.fieldErrors); setError((reason as Error).message); }
    finally { setSubmitting(false); }
  };
  return <div className="dialog-backdrop" role="presentation" onMouseDown={(event) => { if (event.currentTarget === event.target) onClose(); }}>
    <form className="dialog" role="dialog" aria-modal="true" aria-labelledby="staff-title" onSubmit={submit}>
      <div className="dialog-heading"><h2 id="staff-title">创建教职工账号</h2><button type="button" aria-label="关闭" onClick={onClose}>×</button></div>
      {([['username', '工号'], ['displayName', '姓名'], ['email', '邮箱'], ['password', '初始密码'], ['college', '学院']] as const).map(([key, label]) => <label key={key}>{label}
        <input required={key !== 'college'} type={key === 'password' ? 'password' : key === 'email' ? 'email' : 'text'} value={form[key]} onChange={(event) => setForm((current) => ({ ...current, [key]: event.target.value }))} />{fieldErrors[key] && <span className="field-error">{fieldErrors[key]}</span>}
      </label>)}
      <label>账号类型<select value={form.role} onChange={(event) => setForm((current) => ({ ...current, role: event.target.value as 'TA' | 'TEACHER' }))}><option value="TEACHER">教师</option><option value="TA">助教</option></select></label>
      {error && <p className="error" role="alert">{error}</p>}
      <p className="muted">密码仅提交给服务端处理，不会记录在完成文档中。</p>
      <div className="dialog-actions"><button type="button" onClick={onClose}>取消</button><button className="primary" disabled={submitting}>{submitting ? '正在创建…' : '创建'}</button></div>
    </form>
  </div>;
}
