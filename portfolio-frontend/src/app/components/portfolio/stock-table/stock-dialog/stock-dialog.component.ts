import { Component, Inject, OnInit } from '@angular/core';
import { FormControl, FormGroup, Validators, ReactiveFormsModule } from '@angular/forms';
import {
  MAT_DIALOG_DATA,
  MatDialog,
  MatDialogRef,
  MatDialogTitle,
  MatDialogContent,
  MatDialogActions
} from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatButtonModule } from '@angular/material/button';
import { MatSelectModule } from '@angular/material/select';
import { NgForOf, NgIf, AsyncPipe } from '@angular/common';
import { filter, map, Observable, startWith } from 'rxjs';
import { MatAutocompleteModule } from '@angular/material/autocomplete';
import { Group, GroupService } from '../../../services/group.service';
import { MatDatepickerModule } from '@angular/material/datepicker';
import { MatNativeDateModule } from '@angular/material/core';
import { CALENDAR_PROVIDERS } from '../../../../core/i18n/calendar';
import { t } from '../../../../core/i18n/i18n';
import { TranslatePipe } from '../../../../core/i18n/i18n.pipes';
import { MatIconModule } from '@angular/material/icon';
import { StockService, Stock, StockListItem, StockRequest } from '../../../services/stock.service';
import { fromIsoDate, toIsoDate } from '../../../services/dates';
import { reason } from '../../../services/reason';
import { saveEdited } from '../../sold-or-mistake/quantity-change';
import { HttpErrorResponse } from '@angular/common/http';
import { FormErrorComponent } from '../../../../shared/components/form-error/form-error.component';

@Component({
  selector: 'app-stock-dialog',
  standalone: true,
  imports: [
    FormErrorComponent,
    TranslatePipe,
    MatDialogTitle,
    MatDialogContent,
    MatFormFieldModule,
    MatInputModule,
    MatDialogActions,
    MatButtonModule,
    MatSelectModule,
    NgForOf,
    ReactiveFormsModule,
    MatAutocompleteModule,
    AsyncPipe,
    NgIf,
    MatDatepickerModule,
    MatNativeDateModule,
    MatIconModule
  ],
  providers: [CALENDAR_PROVIDERS],
  templateUrl: './stock-dialog.component.html',
  styleUrls: ['./stock-dialog.component.css']
})
export class StockDialogComponent implements OnInit {
  groups: Group[] = [];
  stockForm: FormGroup;
  filteredStockList: Observable<StockListItem[]>;
  isEditMode: boolean;
  errorMessage = '';

  constructor(
    public dialogRef: MatDialogRef<StockDialogComponent>,
    @Inject(MAT_DIALOG_DATA) public data: { element?: Stock; stockList: StockListItem[] },
    private readonly groupService: GroupService,
    private readonly stockService: StockService,
    private readonly dialog: MatDialog
  ) {
    this.isEditMode = !!data.element;

    this.stockForm = new FormGroup({
      // the server does not change which asset a purchase is of
      name: new FormControl({ value: '', disabled: this.isEditMode }, Validators.required),
      symbol: new FormControl({ value: '', disabled: true }),
      exchange: new FormControl({ value: '', disabled: true }),
      quantity: new FormControl('', Validators.required),
      price: new FormControl('', Validators.required),
      purchaseDate: new FormControl(new Date(), Validators.required),
      groupId: new FormControl(''),
    });

    this.filteredStockList = new Observable<StockListItem[]>();
  }

  ngOnInit(): void {
    this.groupService.getAllGroups().subscribe({
      next: (groups) => {
        this.groups = groups;

        if (this.isEditMode && this.data.element) {
          const selectedGroup = this.data.element.groupName
            ? this.groups.find(g => g.name === this.data.element!.groupName)
            : undefined;

          this.stockForm.patchValue({
            name: this.data.element.name,
            symbol: this.data.element.symbol,
            exchange: this.data.element.exchange,
            quantity: this.data.element.quantity,
            price: this.data.element.price,
            purchaseDate: fromIsoDate(this.data.element.purchaseDate),
            groupId: selectedGroup ? selectedGroup.id : ''
          });
        }
      },
      error: (error) => {
        console.error('Error fetching groups:', error);
      }
    });

    this.filteredStockList = this.stockForm.get('name')!.valueChanges.pipe(
      startWith(''),
      map(value => this._filter(this.displayFn(value)))
    );

    this.stockForm.get('name')!.valueChanges.subscribe(value => {
      // an existing purchase keeps its asset, so nothing is looked up while editing
      if (this.isEditMode) {
        return;
      }
      const selected = this.chosen(value);
      if (selected) {
        this.stockForm.patchValue({
          symbol: selected.symbol,
          exchange: selected.exchange
        }, {emitEvent: false});
      } else {
        this.stockForm.patchValue({
          symbol: '',
          exchange: ''
        }, {emitEvent: false});
      }
    });
  }

  /** The picked list entry; a typed name counts only if exactly one entry has it. */
  private chosen(value: string | StockListItem): StockListItem | undefined {
    if (typeof value !== 'string') {
      return value;
    }
    const matches = this.data.stockList.filter(stock => stock.name === value);
    return matches.length === 1 ? matches[0] : undefined;
  }

  private _filter(value: string): StockListItem[] {
    const filterValue = value.toLowerCase();
    return this.data.stockList.filter(stock => stock.name.toLowerCase().includes(filterValue)).slice(0, 20);
  }

  displayFn(value?: string | StockListItem): string {
    return typeof value === 'string' ? value : value?.name ?? '';
  }

  private showFailure(error: HttpErrorResponse): void {
    console.error('Saving failed:', error);
    this.errorMessage = reason(error, t('form.saveFailed'));
  }

  onCancel(): void {
    this.dialogRef.close();
  }

  onSave(): void {
    if (this.stockForm.valid) {
      this.errorMessage = '';
      const formData = this.stockForm.getRawValue();

      const formattedDate = toIsoDate(new Date(formData.purchaseDate));

      const stockData: StockRequest = {
        symbol: formData.symbol,
        name: this.displayFn(formData.name),
        exchange: formData.exchange,
        quantity: formData.quantity,
        price: formData.price,
        purchaseDate: formattedDate,
        groupId: formData.groupId,
      };

      const lot = this.data.element;
      const request: Observable<unknown> = lot
        ? saveEdited(this.dialog, {...lot, purchaseDate: formattedDate}, formData.quantity,
          change => this.stockService.updateStock(lot.id, {...stockData, change}))
        : this.stockService.createStock(stockData);
      request.pipe(filter(saved => saved !== false)).subscribe({
        next: () => this.dialogRef.close(true),
        error: (error) => this.showFailure(error)
      });
    }
  }
}
