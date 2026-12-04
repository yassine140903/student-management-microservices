import { Routes } from '@angular/router';

export default [
  { path: '', title: 'Students', loadComponent: () => import('./student-list') },
  { path: 'new', title: 'New student', loadComponent: () => import('./student-form') },
  { path: ':id', title: 'Student', loadComponent: () => import('./student-detail') },
  { path: ':id/edit', title: 'Edit student', loadComponent: () => import('./student-form') },
] satisfies Routes;
