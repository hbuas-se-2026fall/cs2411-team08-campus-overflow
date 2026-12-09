import { Link, useParams } from 'react-router-dom';
import { useAuth } from '../auth';
import { useCourse } from '../course';

export function TeacherWorkspacePage() {
  const { courseId } = useParams();
  const { me } = useAuth();
  const { currentCourse } = useCourse();
  const id = courseId ? Number(courseId) : currentCourse?.id;
  const course = me?.courses.find((item) => item.id === id);
  if (!course || (course.myRole !== 'TEACHER' && course.myRole !== 'TA' && me?.role !== 'ADMIN')) return <div className="state state-error"><strong>无课程管理权限</strong><span>此工作台仅对本课程教师、授权助教和管理员开放。</span><Link to="/courses">返回我的课程</Link></div>;
  return <section>
    <div className="page-heading"><div><Link to={`/courses/${course.id}/questions`}>← {course.code} · {course.name}</Link><h1>教师 / 助教工作台</h1><p className="muted">课程审核队列</p></div></div>
    <div className="panel"><h2>审核队列暂不可用</h2><p>当前后端尚未提供课程审核任务列表、任务详情、领取或处理接口。为避免展示伪造任务或发送无效操作，本页不会生成队列数据或操作按钮。</p></div>
    <div className="notice-grid"><div className="panel"><h2>待后端接入</h2><ul><li>待审核与证据不足任务</li><li>举报和超时未解决任务</li><li>认证失效任务</li><li>AI 草稿和引用审核</li></ul></div>
      <div className="panel"><h2>可用课程入口</h2><p>现阶段可查看问题和成员，并打开已接入的课程资料页面。</p><p><Link to={`/courses/${course.id}/questions`}>课程问题</Link> · <Link to={`/courses/${course.id}/members`}>课程成员</Link> · <Link to={`/courses/${course.id}/materials`}>课程资料</Link></p></div></div>
  </section>;
}
