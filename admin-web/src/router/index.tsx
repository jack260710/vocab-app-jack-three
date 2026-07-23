import React from 'react';
import { Navigate, RouteObject } from 'react-router-dom';
import AdminLayout from '@/layouts/AdminLayout';
import Dashboard from '@/pages/Dashboard';
import UserMgmt from '@/pages/UserMgmt';
import ContentMgmt from '@/pages/ContentMgmt';
import AuditLog from '@/pages/AuditLog';
import SystemMonitor from '@/pages/SystemMonitor';

export const routes: RouteObject[] = [
  {
    path: '/',
    element: <AdminLayout />,
    children: [
      { index: true, element: <Navigate to="/dashboard" replace /> },
      { path: 'dashboard', element: <Dashboard /> },
      { path: 'users', element: <UserMgmt /> },
      { path: 'content', element: <ContentMgmt /> },
      { path: 'audit', element: <AuditLog /> },
      { path: 'monitor', element: <SystemMonitor /> },
    ],
  },
];
