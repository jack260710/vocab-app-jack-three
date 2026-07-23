import React from 'react';
import { Card, Row, Col, Typography } from 'antd';
import {
  LineChart,
  Line,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  Legend,
  PieChart,
  Pie,
  Cell,
  ResponsiveContainer,
} from 'recharts';

const { Title } = Typography;

const lineData = [
  { name: '1月', 新增用户: 400, 活跃用户: 2400 },
  { name: '2月', 新增用户: 600, 活跃用户: 2210 },
  { name: '3月', 新增用户: 800, 活跃用户: 2290 },
  { name: '4月', 新增用户: 700, 活跃用户: 2000 },
  { name: '5月', 新增用户: 900, 活跃用户: 2181 },
  { name: '6月', 新增用户: 1100, 活跃用户: 2500 },
];

const pieData = [
  { name: '小学', value: 1048 },
  { name: '初中', value: 735 },
  { name: '高中', value: 580 },
  { name: '大学', value: 484 },
];

const PIE_COLORS = ['#8884d8', '#83a6ed', '#8dd1e1', '#82ca9d'];

export default function Dashboard() {
  return (
    <div>
      <Title level={4}>运营看板</Title>
      <Row gutter={16}>
        <Col span={16}>
          <Card title="用户增长趋势">
            <ResponsiveContainer width="100%" height={300}>
              <LineChart data={lineData}>
                <CartesianGrid strokeDasharray="3 3" />
                <XAxis dataKey="name" />
                <YAxis />
                <Tooltip />
                <Legend />
                <Line type="monotone" dataKey="新增用户" stroke="#8884d8" />
                <Line type="monotone" dataKey="活跃用户" stroke="#82ca9d" />
              </LineChart>
            </ResponsiveContainer>
          </Card>
        </Col>
        <Col span={8}>
          <Card title="用户学段分布">
            <ResponsiveContainer width="100%" height={300}>
              <PieChart>
                <Pie
                  data={pieData}
                  dataKey="value"
                  nameKey="name"
                  cx="50%"
                  cy="50%"
                  outerRadius={100}
                  label
                >
                  {pieData.map((entry, index) => (
                    <Cell
                      key={`cell-${index}`}
                      fill={PIE_COLORS[index % PIE_COLORS.length]}
                    />
                  ))}
                </Pie>
                <Tooltip />
              </PieChart>
            </ResponsiveContainer>
          </Card>
        </Col>
      </Row>
    </div>
  );
}
