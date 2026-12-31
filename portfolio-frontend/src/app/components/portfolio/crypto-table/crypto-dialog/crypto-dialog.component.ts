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
import { CryptoService, Crypto, CryptoListItem, CryptoRequest } from '../../../services/crypto.service';
import { fromIsoDate, toIsoDate } from '../../../services/dates';
import { reason } from '../../../services/reason';
import { saveEdited } from '../../sold-or-mistake/quantity-change';
import { HttpErrorResponse } from '@angular/common/http';
import { FormErrorComponent } from '../../../../shared/components/form-error/form-error.component';

@Component({
  selector: 'app-crypto-dialog',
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
  templateUrl: './crypto-dialog.component.html',
  styleUrls: ['./crypto-dialog.component.css']
})
export class CryptoDialogComponent implements OnInit {
  groups: Group[] = [];
  cryptoForm: FormGroup;
  filteredCryptoList: Observable<CryptoListItem[]>;
  isEditMode: boolean;
  errorMessage = '';

  constructor(
    public dialogRef: MatDialogRef<CryptoDialogComponent>,
    @Inject(MAT_DIALOG_DATA) public data: { element?: Crypto; cryptoList: CryptoListItem[] },
    private readonly groupService: GroupService,
    private readonly cryptoService: CryptoService,
    private readonly dialog: MatDialog
  ) {
    this.isEditMode = !!data.element;

    this.cryptoForm = new FormGroup({
      // the server does not change which asset a purchase is of
      name: new FormControl({ value: '', disabled: this.isEditMode }, Validators.required),
      id: new FormControl(''),
      symbol: new FormControl({ value: '', disabled: true }),
      quantity: new FormControl('', Validators.required),
      price: new FormControl('', Validators.required),
      purchaseDate: new FormControl(new Date(), Validators.required),
      groupId: new FormControl(''),
    });

    this.filteredCryptoList = new Observable<CryptoListItem[]>();
  }

  ngOnInit(): void {
    this.groupService.getAllGroups().subscribe({
      next: (groups) => {
        this.groups = groups;

        if (this.isEditMode && this.data.element) {
          const selectedGroup = this.data.element.groupName
            ? this.groups.find(g => g.name === this.data.element!.groupName)
            : undefined;

          this.cryptoForm.patchValue({
            name: this.data.element.name,
            id: this.data.element.coinId,
            symbol: this.data.element.symbol,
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

    this.filteredCryptoList = this.cryptoForm.get('name')!.valueChanges.pipe(
      startWith(''),
      map(value => this._filter(this.displayFn(value)))
    );

    this.cryptoForm.get('name')!.valueChanges.subscribe(value => {
      // an existing purchase keeps its asset, so nothing is looked up while editing
      if (this.isEditMode) {
        return;
      }
      const selected = this.chosen(value);
      if (selected) {
        this.cryptoForm.patchValue({
          id: selected.id,
          symbol: selected.symbol
        }, {emitEvent: false});
      } else {
        this.cryptoForm.patchValue({
          id: '',
          symbol: ''
        }, {emitEvent: false});
      }
    });
  }

  /** The picked list entry; a typed name counts only if exactly one entry has it. */
  private chosen(value: string | CryptoListItem): CryptoListItem | undefined {
    if (typeof value !== 'string') {
      return value;
    }
    const matches = this.data.cryptoList.filter(crypto => crypto.name === value);
    return matches.length === 1 ? matches[0] : undefined;
  }

  private _filter(value: string): CryptoListItem[] {
    const filterValue = value.toLowerCase();
    return this.data.cryptoList.filter(crypto => crypto.name.toLowerCase().includes(filterValue)).slice(0, 20);
  }

  displayFn(value?: string | CryptoListItem): string {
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
    if (this.cryptoForm.valid) {
      this.errorMessage = '';
      const formData = this.cryptoForm.getRawValue();

      const formattedDate = toIsoDate(new Date(formData.purchaseDate));

      const cryptoData: CryptoRequest = {
        id: formData.id,
        quantity: formData.quantity,
        price: formData.price,
        purchaseDate: formattedDate,
        groupId: formData.groupId,
      };

      const lot = this.data.element;
      const request: Observable<unknown> = lot
        ? saveEdited(this.dialog, {...lot, purchaseDate: formattedDate}, formData.quantity,
          change => this.cryptoService.updateCrypto(lot.id, {...cryptoData, change}))
        : this.cryptoService.createCrypto(cryptoData);
      request.pipe(filter(saved => saved !== false)).subscribe({
        next: () => this.dialogRef.close(true),
        error: (error) => this.showFailure(error)
      });
    }
  }
}
