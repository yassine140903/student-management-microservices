import { Routes } from '@angular/router';

export default [
  { path: '', title: 'Courses', loadComponent: () => import('./course-list') },
  { path: 'new', title: 'New course', loadComponent: () => import('./course-form') },
  { path: ':id', title: 'Course', loadComponent: () => import('./course-detail') },
  { path: ':id/edit', title: 'Edit course', loadComponent: () => import('./course-form') },
] satisfies Routes;
