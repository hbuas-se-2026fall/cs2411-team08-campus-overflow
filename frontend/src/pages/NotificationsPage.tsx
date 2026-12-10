import { useCallback, useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api';
import { EmptyState, ErrorState, LoadingState } from '../components/AsyncState';
import type { Notification, Page } from '../types';

const PAGE_SIZE = 20;
const typeLabels: Record<string, string> = {
  ANSWER_RECEIVED: '收到回答', ANSWER_ACCEPTED: '回答被采纳', ANSWER_ENDORSED: '回答获得认证',
  ANSWER_UNACCEPTED: '撤销采纳', ENDORSEMENT_REVOKED: '撤销认证', MEMBER_REMOVED: '课程成员变更',
  MENTIONED: '评论提及', BOUNTY_AWARDED: '悬赏结果', BADGE_AWARDED: '徽章变更',
};

export function NotificationsPage() {
  const [result, setResult] = useState<Page<Notification> | null>(null);
  const [page, setPage] = useState(1);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const opening = useRef(new Set<number>());
  const load = useCallback(async () => {
    setLoading(true);
    try { setResult(await api.notifications(page, PAGE_SIZE)); setError(''); }
    catch (reason) { setError((reason as Error).message); }
    finally { setLoading(false); }
  }, [page]);
  useEffect(() => { void load(); }, [load]);
  const notifyChanged = () => window.dispatchEvent(new Event('notifications:changed'));
  /** 点标题打开通知即视为已读：乐观更新列表，不整页刷新（跳转马上发生）。 */
  const openNotification = async (id: number) => {
    if (opening.current.has(id)) return;
    opening.current.add(id);
    try {
      await api.readNotification(id);
      setResult((current) => current && {
        ...current,
        items: current.items.map((item) => item.id === id ? { ...item, read: true } : item),
      });
      notifyChanged();
    } catch {
      // 已读失败不影响跳转；列表仍显示未读，用户可以再用「标记已读」重试
    } finally {
      opening.current.delete(id);
    }
  };
  const markRead = async (id: number) => {
    setBusy(true); setError('');
    try { await api.readNotification(id); await load(); notifyChanged(); }
    catch (reason) { setError((reason as Error).message); }
    finally { setBusy(false); }
  };
  const markAllRead = async () => {
    setBusy(true); setError('');
    try { await api.readAll(); await load(); notifyChanged(); }
    catch (reason) { setError((reason as Error).message); }
    finally { setBusy(false); }
  };
  const items = result?.items ?? [];
  const totalPages = Math.max(1, Math.ceil((result?.total ?? 0) / PAGE_SIZE));
  return <section className="form-page">
    <div className="page-heading"><h1>通知中心</h1>
      <button disabled={busy || loading || !result?.total} onClick={() => void markAllRead()}>{busy ? '正在更新…' : '全部标记为已读'}</button>
    </div>
    {error && <ErrorState message={error} onRetry={busy ? undefined : () => void load()} />}
    {loading ? <LoadingState label="正在加载通知" /> : items.length === 0 ? (!error && <EmptyState title="暂时没有通知" />) : <>
      <ul className="plain notification-list">{items.map((item) => {
        const courseLink = /^\/courses\/\d+$/.test(item.link);
        const target = courseLink ? `${item.link}/questions` : item.link;
        const supported = courseLink || /^\/(?:questions|users)\/\d+(?:#[\w-]+)?$/.test(item.link);
        const canOpen = item.accessible && supported;
        return <li key={item.id} className={`notification-item${item.read ? ' is-read' : ' is-unread'}`}>
          <div className="notification-main">
            <div className="notification-meta"><span className="tag">{typeLabels[item.type] ?? item.type}</span>
              <span className={item.read ? 'muted' : 'notification-unread'}>{item.read ? '已读' : '未读'}</span>
              <time className="muted" dateTime={item.createdAt}>{new Date(item.createdAt).toLocaleString('zh-CN')}</time>
            </div>
            {canOpen ? <Link className="notification-title" to={target} onClick={() => { void openNotification(item.id); }}>{item.title}</Link> : <strong className="notification-title">{item.title}</strong>}
            {!canOpen && <span className="muted">{item.accessible ? '此通知暂无可打开的页面。' : '关联内容已不可用，或你已失去访问权限。'}</span>}
          </div>
          {!item.read && <button disabled={busy} onClick={() => void markRead(item.id)}>标记已读</button>}
        </li>;
      })}</ul>
      <div className="pagination" aria-label="通知分页"><span className="muted">共 {result?.total ?? 0} 条 · 第 {page}/{totalPages} 页</span>
        <button disabled={page <= 1 || busy} onClick={() => setPage((value) => value - 1)}>上一页</button>
        <button disabled={page >= totalPages || busy || !!error} onClick={() => setPage((value) => value + 1)}>下一页</button>
      </div>
    </>}
  </section>;
}
