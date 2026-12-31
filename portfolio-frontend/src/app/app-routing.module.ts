import { NgModule } from '@angular/core';
import {RouterModule, Routes} from '@angular/router';
import {LoginComponent} from './components/login/login.component';
import {LoginGuard} from './core/guards/login.guard';
import {RegisterComponent} from './components/register/register.component';
import {Oauth2RedirectComponent} from './components/oauth2-redirect/oauth2-redirect.component';
import {AuthGuard} from './core/guards/auth.guard';
import {NotFoundComponent} from './components/not-found/not-found.component';

export const routes: Routes = [
  { path: '', component: LoginComponent, canActivate: [LoginGuard] },
  { path: 'register', component: RegisterComponent, canActivate: [LoginGuard] },
  { path: 'oauth2/redirect', component: Oauth2RedirectComponent },
  {
    path: 'dashboard',
    loadChildren: () => import('./components/dashboard/dashboard.module').then(m => m.DashboardModule),
    canActivate: [AuthGuard]
  },
  {
    path: 'portfolio',
    loadComponent: () => import('./components/portfolio/portfolio.component').then(m => m.PortfolioComponent),
    canActivate: [AuthGuard]
  },
  {
    path: 'transactions',
    loadComponent: () => import('./components/transactions/transactions.component').then(m => m.TransactionsComponent),
    canActivate: [AuthGuard]
  },
  {
    path: 'transactions/upload',
    loadComponent: () => import('./components/transactions/upload/upload.component').then(m => m.UploadComponent),
    canActivate: [AuthGuard]
  },
  {
    path: 'transactions/sort-out',
    loadComponent: () => import('./components/transactions/sort-out/sort-out.component').then(m => m.SortOutComponent),
    canActivate: [AuthGuard]
  },
  {
    path: 'transactions/categories',
    loadComponent: () => import('./components/transactions/categories/categories.component').then(m => m.CategoriesComponent),
    canActivate: [AuthGuard]
  },
  {
    path: 'transactions/accounts',
    loadComponent: () => import('./components/transactions/bank-accounts/bank-accounts.component').then(m => m.BankAccountsComponent),
    canActivate: [AuthGuard]
  },
  {
    path: 'cash-flow',
    loadComponent: () => import('./components/cash-flow/cash-flow.component').then(m => m.CashFlowComponent),
    canActivate: [AuthGuard]
  },
  {
    path: 'cash-flow/category/:id',
    loadComponent: () => import('./components/transactions/category-payments/category-payments.component').then(m => m.CategoryPaymentsComponent),
    canActivate: [AuthGuard]
  },
  {
    path: 'profile',
    loadComponent: () => import('./components/profile/profile.component').then(m => m.ProfileComponent),
    canActivate: [AuthGuard]
  },
  { path: '**', component: NotFoundComponent },
];

@NgModule({
  imports: [RouterModule.forRoot(routes)],
  exports: [RouterModule]
})
export class AppRoutingModule { }
