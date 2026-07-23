import React from 'react';
import { Routes, Route, Navigate } from 'react-router-dom';
import AdminLayout from '@/layouts/AdminLayout';
import Dashboard from '@/pages/Dashboard';
import UserMgmt from '@/pages/UserMgmt';
import ContentMgmt from '@/pages/ContentMgmt';
import AuditLog from '@/pages/AuditLog';
import SystemMonitor from '@/pages/SystemMonitor';

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<AdminLayout />}>
        <Route index element={<Navigate to="/dashboard" replace />} />
        <Route path="dashboard" element={<Dashboard />} />
        <Route path="users" element={<UserMgmt />} />
        <Route path="content" element={<ContentMgmt />} />
        <Route path="audit" element={<AuditLog />} />
        <Route path="monitor" element={<SystemMonitor />} />
      </Route>
    </Routes>
  );
}
