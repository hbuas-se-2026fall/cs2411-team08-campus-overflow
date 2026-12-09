import { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api } from '../api';
import { useAuth } from '../auth';
import { EmptyState, ErrorState, LoadingState } from '../components/AsyncState';
import type { CourseMaterial, Page } from '../types';

const labels: Record<string, string> = { UPLOADED: '已上传', PROCESSING: '处理中', READY: '待发布', PUBLISHED: '已发布', FAILED: '处理失败', DISABLED: '已停用' };

export function CourseMaterialsPage() {
  const { courseId } = useParams();
  const id = Number(courseId);
  const { me } = useAuth();
  const course = me?.courses.find((item) => item.id === id);
  const [result, setResult] = useState<Page<CourseMaterial> | null>(null);
  const [loading, setLoading] = useState(true);
  const [page, setPage] = useState(1);
  const [error, setError] = useState('');
  const [busyId, setBusyId] = useState<number | null>(null);
  const canManage = me?.role === 'ADMIN' || course?.myRole === 'TEACHER' || course?.myRole === 'TA';
  const load = useCallback(async () => {
    setLoading(true);
    try { setResult(await api.courseMaterials(id, page, 20)); setError(''); }
    catch (reason) { setError((reason as Error).message); }
    finally { setLoading(false); }
  }, [id, page]);
  useEffect(() => { if (course) void load(); else setLoading(false); }, [course, load]);
  if (!Number.isFinite(id) || !course) return <div className="state state-error"><strong>Course access required</strong><span>Join the course before viewing its materials.</span><Link to="/courses">My courses</Link></div>;
  const act = async (material: CourseMaterial, action: 'publish' | 'disable') => {
    if (action === 'disable' && !window.confirm('Disable this material? It will no longer be available as a source for new AI answers.')) return;
    setBusyId(material.id); setError('');
    try { if (action === 'publish') await api.publishMaterial(material.id); else await api.disableMaterial(material.id); await load(); }
    catch (reason) { setError((reason as Error).message); }
    finally { setBusyId(null); }
  };
  return <section>
    <div className="page-heading"><div><Link to={`/courses/${id}/questions`}>← {course.code} · {course.name}</Link><h1>课程资料</h1><p className="muted">当前服务支持资料清单、发布和停用；尚无浏览器文件上传入口。</p></div></div>
    {error && <ErrorState message={error} onRetry={() => void load()} />}
    {loading ? <LoadingState label="正在加载资料" /> : (result?.items.length ?? 0) === 0 ? <EmptyState title="暂无课程资料" /> : <>
      <div className="table-wrap"><table className="board"><thead><tr><th>名称</th><th>格式</th><th>状态</th><th>上传者</th><th>上传时间</th>{canManage && <th>操作</th>}</tr></thead><tbody>
        {result?.items.map((material) => <tr key={material.id}><td>{material.title}</td><td>{material.contentType}</td><td>{labels[material.status] ?? material.status}</td><td>#{material.uploaderId}</td><td>{new Date(material.createdAt).toLocaleString('zh-CN')}</td>
          {canManage && <td>{material.status === 'READY' && <button disabled={busyId === material.id} onClick={() => void act(material, 'publish')}>发布</button>}{material.status === 'PUBLISHED' && <button disabled={busyId === material.id} onClick={() => void act(material, 'disable')}>停用</button>}{material.status !== 'READY' && material.status !== 'PUBLISHED' && <span className="muted">暂无可用操作</span>}</td>}
        </tr>)}
      </tbody></table></div>
      <div className="pagination"><span className="muted">共 {result?.total ?? 0} 条 · 第 {page}/{Math.max(1, Math.ceil((result?.total ?? 0) / 20))} 页</span><button disabled={page <= 1 || loading || busyId !== null} onClick={() => setPage((current) => current - 1)}>上一页</button><button disabled={page >= Math.max(1, Math.ceil((result?.total ?? 0) / 20)) || loading || busyId !== null} onClick={() => setPage((current) => current + 1)}>下一页</button></div>
    </>}
  </section>;
}
