import { Routes } from '@angular/router';
import { Shell } from './core/layout/shell';

export const routes: Routes = [
  {
    path: '',
    component: Shell,
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'enrollments' },
      {
        path: 'enrollments',
        loadChildren: () => import('./features/enrollments/enrollments.routes'),
      },
      {
        path: 'students',
        loadChildren: () => import('./features/students/students.routes'),
      },
      {
        path: 'courses',
        loadChildren: () => import('./features/courses/courses.routes'),
      },
      {
        path: 'departments',
        loadChildren: () => import('./features/departments/departments.routes'),
      },
      {
        path: 'scenarios',
        title: 'Test scenarios',
        loadComponent: () => import('./features/scenarios/scenarios'),
      },
      {
        path: '**',
        title: 'Page not found',
        loadComponent: () => import('./features/not-found/not-found'),
      },
    ],
  },
];
