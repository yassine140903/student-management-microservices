import { Routes } from '@angular/router';

export default [
  { path: '', title: 'Departments', loadComponent: () => import('./department-list') },
  { path: 'new', title: 'New department', loadComponent: () => import('./department-form') },
  { path: ':id', title: 'Department', loadComponent: () => import('./department-detail') },
  { path: ':id/edit', title: 'Edit department', loadComponent: () => import('./department-form') },
] satisfies Routes;
