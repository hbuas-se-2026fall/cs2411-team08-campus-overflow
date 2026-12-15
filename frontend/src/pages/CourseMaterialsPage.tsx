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
  const [file, setFile] = useState<File | null>(null);
  const [title, setTitle] = useState('');
  const [uploading, setUploading] = useState(false);
  const [uploadMsg, setUploadMsg] = useState('');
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
    if (action === 'disable' && !window.confirm('停用后该资料将不再作为 AI 参考来源，确认继续？')) return;
    setBusyId(material.id); setError('');
    try { if (action === 'publish') await api.publishMaterial(material.id); else await api.disableMaterial(material.id); await load(); }
    catch (reason) { setError((reason as Error).message); }
    finally { setBusyId(null); }
  };
  const onUpload = async () => {
    if (!file || !title.trim()) { setUploadMsg('请选择文件并填写资料标题'); return; }
    setUploading(true); setUploadMsg(''); setError('');
    try {
      const created = await api.uploadMaterial(id, file, title.trim());
      setUploadMsg(`已上传「${created.title}」（状态：${labels[created.status] ?? created.status}），解析完成后记得点「发布」。`);
      setFile(null); setTitle('');
      await load();
    } catch (reason) { setUploadMsg(''); setError((reason as Error).message); }
    finally { setUploading(false); }
  };
  return <section>
    <div className="page-heading"><div><Link to={`/courses/${id}/questions`}>← {course.code} · {course.name}</Link><h1>课程资料</h1><p className="muted">教师可上传 Markdown / Word 资料；解析成功后发布为 AI 参考来源。</p></div></div>
    {canManage && <div className="panel upload-panel">
      <h2>上传资料</h2>
      <div className="upload-row">
        <input type="text" placeholder="资料标题" value={title} onChange={(event) => setTitle(event.target.value)} maxLength={100} />
        <input type="file" accept=".md,.markdown,.doc,.docx" onChange={(event) => setFile(event.target.files?.[0] ?? null)} />
        <button className="primary" disabled={uploading || !file} onClick={() => void onUpload()}>{uploading ? '上传中…' : '上传并解析'}</button>
      </div>
      <p className="muted">支持 Markdown（.md / .markdown）与 Word（.doc / .docx），单个文件不超过 20MB。上传后为「已上传 / 处理中」，解析完成变为「待发布」，发布后才会被 AI 参考引用。</p>
      {uploadMsg && <p className="ok" role="status">{uploadMsg}</p>}
    </div>}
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
