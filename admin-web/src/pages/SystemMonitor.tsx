import React from 'react';
import { Card, Row, Col, Statistic, Typography } from 'antd';

const { Title } = Typography;

export default function SystemMonitor() {
  return (
    <div>
      <Title level={4}>系统监控</Title>
      <Row gutter={16}>
        <Col span={6}>
          <Card>
            <Statistic title="CPU 使用率" value={42.3} suffix="%" />
          </Card>
        </Col>
        <Col span={6}>
          <Card>
            <Statistic title="内存使用率" value={68.1} suffix="%" />
          </Card>
        </Col>
        <Col span={6}>
          <Card>
            <Statistic title="在线用户数" value={1280} />
          </Card>
        </Col>
        <Col span={6}>
          <Card>
            <Statistic title="今日学习单词数" value={9527} />
          </Card>
        </Col>
      </Row>
    </div>
  );
}
