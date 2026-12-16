import { inject } from '@angular/core';
import { RedirectFunction, Router, Routes } from '@angular/router';

/** These pages now live on the dashboard. `?card=` is kept so a saved job-card link still opens its card. */
const toDashboard: RedirectFunction = ({ queryParams }) => inject(Router).createUrlTree(['/'], { queryParams });

export const routes: Routes = [
  {
    path: '',
    loadComponent: () => import('./shared/layout/shell').then((m) => m.Shell),
    children: [
      {
        path: '',
        pathMatch: 'full',
        loadComponent: () => import('./features/home/home-page').then((m) => m.HomePage),
      },
      {
        path: 'different',
        loadComponent: () => import('./features/different/different-page').then((m) => m.DifferentPage),
      },
      {
        path: 'limmy',
        loadComponent: () => import('./features/limmy/limmy-page').then((m) => m.LimmyPage),
      },
      {
        path: 'how-it-works',
        loadComponent: () => import('./features/how/how-it-works-page').then((m) => m.HowItWorksPage),
      },
      {
        path: 'health',
        loadComponent: () => import('./features/health/health-page').then((m) => m.HealthPage),
      },
      {
        path: 'register',
        loadComponent: () => import('./features/auth/register-page').then((m) => m.RegisterPage),
      },
      {
        path: 'login',
        loadComponent: () => import('./features/auth/login-page').then((m) => m.LoginPage),
      },
      {
        path: 'auth/continue',
        loadComponent: () => import('./features/auth/continue-page').then((m) => m.ContinuePage),
      },
      {
        path: 'resume',
        loadComponent: () => import('./features/resume/resume-page').then((m) => m.ResumePage),
      },
      { path: 'review', redirectTo: toDashboard },
      { path: 'knowledge', redirectTo: toDashboard },
      {
        path: 'profile',
        loadComponent: () => import('./features/profile/profile-page').then((m) => m.ProfilePage),
      },
      {
        path: 'experience',
        loadComponent: () => import('./features/experience/experience-page').then((m) => m.ExperiencePage),
      },
      {
        path: 'experience/:id',
        loadComponent: () => import('./features/experience/job-page').then((m) => m.JobPage),
      },
      {
        path: 'projects',
        loadComponent: () => import('./features/projects/projects-page').then((m) => m.ProjectsPage),
      },
      {
        path: 'projects/:id',
        loadComponent: () => import('./features/projects/project-page').then((m) => m.ProjectPage),
      },
      {
        path: 'education',
        loadComponent: () => import('./features/education/education-page').then((m) => m.EducationPage),
      },
      {
        path: 'education/:id',
        loadComponent: () => import('./features/education/school-page').then((m) => m.SchoolPage),
      },
      {
        path: 'skills',
        loadComponent: () => import('./features/skills/skills-page').then((m) => m.SkillsPage),
      },
      { path: 'applications', redirectTo: toDashboard },
      {
        path: 'mailbox',
        loadComponent: () => import('./features/mail/mail-page').then((m) => m.MailPage),
      },
      {
        path: 'scores',
        loadComponent: () => import('./features/scores/scores-page').then((m) => m.ScoresPage),
      },
      {
        path: 'jobs',
        loadComponent: () => import('./features/jobs/jobs-page').then((m) => m.JobsPage),
      },
      {
        path: 'jobs/:id',
        loadComponent: () => import('./features/jobs/job-match-page').then((m) => m.JobMatchPage),
      },
      {
        path: 'jobs/:id/package',
        loadComponent: () => import('./features/jobs/package-page').then((m) => m.PackagePage),
      },
      {
        path: 'jobs/:id/report',
        loadComponent: () => import('./features/jobs/job-report-page').then((m) => m.JobReportPage),
      },
      {
        path: 'jobs/:id/tailor',
        loadComponent: () => import('./features/tailor/tailor-page').then((m) => m.TailorPage),
      },
      {
        path: 'jobs/:id/interview',
        loadComponent: () => import('./features/interview/interview-page').then((m) => m.InterviewPage),
      },
      {
        path: 'jobs/:id/resume',
        loadComponent: () => import('./features/jobs/tailored-resume-page').then((m) => m.TailoredResumePage),
      },
      {
        path: 'learning',
        loadComponent: () => import('./features/learning/learning-page').then((m) => m.LearningPage),
      },
      {
        path: 'capacity',
        loadComponent: () => import('./features/capacity/capacity-page').then((m) => m.CapacityPage),
      },
      {
        path: 'admin',
        loadComponent: () => import('./features/admin/admin-page').then((m) => m.AdminPage),
      },
      {
        path: 'account',
        loadComponent: () => import('./features/auth/account-page').then((m) => m.AccountPage),
      },
    ],
  },
];
