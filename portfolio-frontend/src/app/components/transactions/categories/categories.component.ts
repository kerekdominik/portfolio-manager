import '../texts';
import { NgTemplateOutlet } from '@angular/common';
import { Component, DestroyRef, inject, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { Key, t } from '../../../core/i18n/i18n';
import { TranslatePipe } from '../../../core/i18n/i18n.pipes';
import { CATEGORY_TYPES, Category, CategoryService, CategoryType } from '../../services/category.service';
import { reason } from '../../services/reason';
import { CategoryLabelComponent } from '../../../shared/category-name/category-label.component';
import { CategoryNamePipe } from '../../../shared/category-name/category-name';
import { TYPE_NAMES } from './category-labels';
import { CategorySelectComponent } from './category-select.component';
import { RememberedCategoriesComponent } from './remembered-categories.component';

@Component({
  selector: 'app-categories',
  standalone: true,
  imports: [CategoryLabelComponent, CategoryNamePipe, CategorySelectComponent, MatProgressSpinner, NgTemplateOutlet, RememberedCategoriesComponent, RouterLink, TranslatePipe],
  templateUrl: './categories.component.html',
  styleUrl: '../transactions.component.css'
})
export class CategoriesComponent implements OnInit {
  readonly types = CATEGORY_TYPES;
  readonly typeNames = TYPE_NAMES;
  state: 'loading' | 'error' | 'ready' = 'loading';
  categories: Category[] = [];
  /** the category being changed, 'new' for one being added */
  edited: Category | 'new' | null = null;
  name = '';
  type: CategoryType = 'SPENDING';
  fixed = false;
  /** the category being deleted */
  deleted: Category | null = null;
  moveTo: number | null = null;
  busy = false;
  errorMessage = '';

  private readonly service = inject(CategoryService);
  private readonly destroyRef = inject(DestroyRef);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.state = 'loading';
    this.service.list().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: categories => {
        this.categories = categories;
        this.state = 'ready';
      },
      error: err => {
        console.error('Failed to load the categories', err);
        this.state = 'error';
      }
    });
  }

  /** How many transactions each has can have changed. The page stays as it is meanwhile. */
  refresh(): void {
    this.service.list().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: categories => this.categories = categories,
      error: err => {
        console.error('Failed to load the categories', err);
        this.state = 'error';
      }
    });
  }

  ofType(type: CategoryType): Category[] {
    return this.categories.filter(category => category.type === type);
  }

  setType(type: string): void {
    this.type = type as CategoryType;
  }

  edit(category: Category | 'new'): void {
    this.close();
    this.edited = category;
    const {name, type, fixed} = category === 'new' ? {name: '', type: 'SPENDING' as const, fixed: false} : category;
    this.name = name ?? '';
    this.type = type;
    this.fixed = fixed;
  }

  askToDelete(category: Category): void {
    this.close();
    this.deleted = category;
  }

  close(): void {
    this.edited = null;
    this.deleted = null;
    this.moveTo = null;
    this.errorMessage = '';
  }

  save(): void {
    const category = {name: this.name.trim(), type: this.type, fixed: this.fixed && this.type === 'SPENDING'};
    if (this.edited === 'new') {
      this.send(this.service.create(category), 'categories.saveFailed');
    } else if (this.edited) {
      this.send(this.service.update(this.edited.id, category), 'categories.saveFailed');
    }
  }

  delete(category: Category): void {
    this.send(this.service.delete(category.id, this.moveTo), 'categories.deleteFailed');
  }

  others(category: Category): Category[] {
    return this.categories.filter(other => other !== category);
  }

  private send(request: Observable<unknown>, failure: Key): void {
    this.busy = true;
    this.errorMessage = '';
    request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.busy = false;
        this.close();
        this.load();
      },
      error: err => {
        this.busy = false;
        this.errorMessage = reason(err, t(failure));
      }
    });
  }
}
