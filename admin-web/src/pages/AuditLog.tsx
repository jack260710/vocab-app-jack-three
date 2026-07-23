import React from 'react';
import { Card, Table, Typography, Alert, Space, DatePicker, Button } from 'antd';
import dayjs from 'dayjs';

const { Title } = Typography;
const { RangePicker } = DatePicker;

const columns = [
  { title: '时间', dataIndex: 'time', key: 'time' },
  { title: '操作人', dataIndex: 'operator', key: 'operator' },
  { title: '操作', dataIndex: 'action', key: 'action' },
  { title: '资源', dataIndex: 'resource', key: 'resource' },
  { title: 'IP', dataIndex: 'ip', key: 'ip' },
  { title: '结果', dataIndex: 'result', key: 'result' },
];

const data = [
  {
    key: '1',
    time: dayjs().format('YYYY-MM-DD HH:mm:ss'),
    operator: 'admin',
    action: '登录',
    resource: '/api/auth/login',
    ip: '192.168.1.10',
    result: '成功',
  },
];

export default function AuditLog() {
  return (
    <div>
      <Title level={4}>审计日志</Title>
      <Alert
        style={{ marginBottom: 16 }}
        type="info"
        showIcon
        message="等保合规提示：审计日志保留期为 6 个月，请勿在此期间删除或篡改日志数据。"
      />
      <Card>
        <Space style={{ marginBottom: 16 }}>
          <RangePicker />
          <Button type="primary">查询</Button>
        </Space>
        <Table columns={columns} dataSource={data} />
      </Card>
    </div>
  );
}
