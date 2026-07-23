import React from 'react';
import { Card, Tabs, Typography } from 'antd';

const { Title } = Typography;

export default function ContentMgmt() {
  return (
    <div>
      <Title level={4}>内容管理</Title>
      <Card>
        <Tabs
          items={[
            {
              key: 'vocabulary',
              label: '词库管理',
              children: <div>词库管理（占位）</div>,
            },
            {
              key: 'textbook',
              label: '教材管理',
              children: <div>教材管理（占位）</div>,
            },
          ]}
        />
      </Card>
    </div>
  );
}
