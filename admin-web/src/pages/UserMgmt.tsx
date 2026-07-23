import React from 'react';
import { Table, Typography } from 'antd';

const { Title } = Typography;

const columns = [
  { title: '用户ID', dataIndex: 'id', key: 'id' },
  { title: '用户名', dataIndex: 'username', key: 'username' },
  { title: '昵称', dataIndex: 'nickname', key: 'nickname' },
  { title: '学段', dataIndex: 'grade', key: 'grade' },
  { title: '注册时间', dataIndex: 'createdAt', key: 'createdAt' },
  { title: '状态', dataIndex: 'status', key: 'status' },
];

const data = [
  {
    key: '1',
    id: '10001',
    username: 'student01',
    nickname: '小明',
    grade: '初中',
    createdAt: '2026-01-15 10:23:00',
    status: '正常',
  },
];

export default function UserMgmt() {
  return (
    <div>
      <Title level={4}>用户管理</Title>
      <Table columns={columns} dataSource={data} />
    </div>
  );
}
