import { Link, useParams } from 'react-router-dom';
import { useAuth } from '../auth';

export function CourseInsightsPage() {
  const id = Number(useParams().courseId);
  const { me } = useAuth();
  const course = me?.courses.find((item) => item.id === id);
  if (!course || (course.myRole !== 'TEACHER' && course.myRole !== 'TA' && me?.role !== 'ADMIN')) return <div className="state state-error"><strong>无课程管理权限</strong><span>教学反馈仅对本课程教师、授权助教和管理员开放。</span><Link to="/courses">返回我的课程</Link></div>;
  return <section>
    <div className="page-heading"><div><Link to={`/courses/${id}/questions`}>← {course.code} · {course.name}</Link><h1>困惑点与课程周报</h1></div></div>
    <div className="panel"><h2>教学反馈数据尚未接入</h2><p>当前后端未提供困惑点聚类、周期周报、跟进状态或重复问题候选接口。本页不展示模拟统计，也不会从单条问题推断教师是否授课或学生是否理解。</p></div>
    <div className="notice-grid"><div className="panel"><h2>待接入的困惑点数据</h2><p>问题数量、去重人数、未解决数量、认证覆盖、代表问题和统计周期。</p></div>
      <div className="panel"><h2>待接入的重复问题复核</h2><p>需要候选关系、采纳与悬赏冲突状态、保留问题选择和合并结果追溯。</p></div></div>
  </section>;
}
