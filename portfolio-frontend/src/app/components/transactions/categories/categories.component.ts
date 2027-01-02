import '../texts';
import { NgTemplateOutlet } from '@angular/common';
import { Component, DestroyRef, inject, OnInit, ViewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { Key, t } from '../../../core/i18n/i18n';
import { TranslatePipe } from '../../../core/i18n/i18n.pipes';
import { CATEGORY_TYPES, Category, CategoryService, CategoryType } from '../../services/category.service';
import { reason } from '../../services/reason';
import { CategoryLabelComponent } from '../../../shared/category-name/category-label.component';
import { CategoryNamePipe, fullName, wholeOf } from '../../../shared/category-name/category-name';
import { TYPE_NAMES } from './category-labels';
import { CategorySelectComponent } from './category-select.component';
import { RememberedCategoriesComponent } from './remembered-categories.component';

@Component({
  selector: 'app-categories',
  standalone: true,
  imports: [CategoryLabelComponent, CategoryNamePipe, CategorySelectComponent, MatProgressSpinner, NgTemplateOutlet, RememberedCategoriesComponent, RouterLink, TranslatePipe],
  templateUrl: './categories.component.html',
  styleUrl: '../transactions.component.css',
  styles: `
    .subcategory {
      margin-left: 24px;
    }`
})
export class CategoriesComponent implements OnInit {
  readonly types = CATEGORY_TYPES;
  readonly typeNames = TYPE_NAMES;
  readonly fullName = fullName;
  readonly wholeOf = wholeOf;
  state: 'loading' | 'error' | 'ready' = 'loading';
  categories: Category[] = [];
  /** the category being changed, 'new' for one being added */
  edited: Category | 'new' | null = null;
  name = '';
  type: CategoryType = 'SPENDING';
  fixed = false;
  /** the category it belongs to, null for a category of its own */
  parentId: number | null = null;
  /** the category being deleted */
  deleted: Category | null = null;
  moveTo: number | null = null;
  busy = false;
  errorMessage = '';

  @ViewChild(RememberedCategoriesComponent) private readonly remembered?: RememberedCategoriesComponent;
  private readonly service = inject(CategoryService);
  private readonly destroyRef = inject(DestroyRef);

  ngOnInit(): void {
    this.load();
  }

  /** @param quietly keep the categories on screen while they are loaded again */
  load(quietly = false): void {
    if (!quietly) {
      this.state = 'loading';
    }
    this.service.list().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: categories => {
        this.categories = categories;
        this.state = 'ready';
        this.busy = false;
      },
      error: err => {
        console.error('Failed to load the categories', err);
        this.state = 'error';
        this.busy = false;
      }
    });
  }

  ofType(type: CategoryType): Category[] {
    return this.categories.filter(category => category.type === type);
  }

  hasSubcategories(category: Category): boolean {
    return this.categories.some(({parentId}) => parentId === category.id);
  }

  /** A subcategory has the type of its category. */
  get canChooseType(): boolean {
    return this.edited === 'new' ? this.parentId === null : this.edited?.parentId === null;
  }

  /** Those the category can be moved into, null if it has to stay where it is. */
  get possibleParents(): Category[] | null {
    const edited = this.edited;
    if (!edited || edited === 'new' || this.hasSubcategories(edited)) {
      return null;
    }
    return this.ofType(this.type).filter(({id, parentId}) => parentId === null && id !== edited.id);
  }

  setType(type: string): void {
    this.type = type as CategoryType;
    this.parentId = null;
  }

  edit(category: Category | 'new'): void {
    this.close();
    this.edited = category;
    const {name, type, fixed, parentId} = category === 'new' ? {name: '', type: 'SPENDING' as const, fixed: false, parentId: null} : category;
    this.name = name ?? '';
    this.type = type;
    this.fixed = fixed;
    this.parentId = parentId;
  }

  addTo({id, type}: Category): void {
    this.edit('new');
    this.type = type;
    this.parentId = id;
  }

  askToDelete(category: Category): void {
    this.close();
    this.deleted = category;
    // also without transactions, so that what is remembered for a subcategory is kept
    this.moveTo = category.parentId;
  }

  close(): void {
    this.edited = null;
    this.deleted = null;
    this.moveTo = null;
    this.errorMessage = '';
  }

  save(): void {
    const category = {name: this.name.trim(), type: this.type, fixed: this.fixed && this.type === 'SPENDING', parentId: this.parentId};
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
        this.close();
        this.load(true);
        // what is remembered can have got another category
        this.remembered?.load();
      },
      error: err => {
        this.busy = false;
        this.errorMessage = reason(err, t(failure));
      }
    });
  }
}
