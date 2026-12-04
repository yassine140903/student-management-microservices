import { Routes } from '@angular/router';

export default [
  { path: '', title: 'Enrollments', loadComponent: () => import('./enrollment-list') },
  { path: 'new', title: 'New enrollment', loadComponent: () => import('./enrollment-form') },
  { path: ':id', title: 'Enrollment', loadComponent: () => import('./enrollment-detail') },
  { path: ':id/edit', title: 'Edit enrollment', loadComponent: () => import('./enrollment-form') },
] satisfies Routes;
