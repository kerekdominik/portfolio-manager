import { Component, EventEmitter, Output } from '@angular/core';
import {filter} from 'rxjs';
import {t} from '../../../core/i18n/i18n';
import {TranslatePipe} from '../../../core/i18n/i18n.pipes';
import {ConfirmDialogComponent} from '../../../shared/components/confirm-dialog/confirm-dialog.component';
import {
  MatCell,
  MatCellDef,
  MatColumnDef,
  MatHeaderCell,
  MatHeaderCellDef,
  MatHeaderRow, MatHeaderRowDef, MatRow, MatRowDef,
  MatTable
} from '@angular/material/table';
import {MatButton, MatIconButton} from '@angular/material/button';
import {MatIcon} from '@angular/material/icon';
import {MatDialog} from '@angular/material/dialog';
import {GroupDialogComponent} from './group-dialog/group-dialog.component';
import {Group, GroupService} from '../../services/group.service';

@Component({
  selector: 'app-groups-table',
  standalone: true,
  imports: [
    TranslatePipe,
    MatTable,
    MatHeaderCell,
    MatColumnDef,
    MatHeaderCellDef,
    MatCellDef,
    MatCell,
    MatIconButton,
    MatIcon,
    MatHeaderRow,
    MatHeaderRowDef,
    MatRow,
    MatRowDef,
    MatButton
  ],
  templateUrl: './groups-table.component.html',
  styleUrl: './groups-table.component.css'
})
export class GroupsTableComponent {
  displayedColumns: string[] = ['name', 'actions'];
  dataSource: Group[] = [];
  /** A group was added, renamed or deleted, so the assets' group names may be out of date. */
  @Output() readonly changed = new EventEmitter<void>();
  errorMessage = '';

  constructor(
    public dialog: MatDialog,
    private readonly groupService: GroupService
  ) {}

  ngOnInit(): void {
    this.loadGroups();
  }

  loadGroups(): void {
    this.groupService.getAllGroups().subscribe({
      next: (groups) => {
        this.dataSource = groups;
      },
      error: (error) => {
        console.error("Error fetching groups:", error);
      }
    });
  }

  openAddDialog(): void {
    const dialogRef = this.dialog.open(GroupDialogComponent, {
      width: '400px'
    });

    dialogRef.afterClosed().subscribe(result => {
      if (result) {
        this.loadGroups(); // Reload groups after adding a new one
        this.changed.emit();
      }
    });
  }

  openEditDialog(element: Group): void {
    const dialogRef = this.dialog.open(GroupDialogComponent, {
      width: '400px',
      data: { id: element.id, name: element.name }
    });

    dialogRef.afterClosed().subscribe(result => {
      if (result) {
        this.loadGroups(); // Reload groups after editing
        this.changed.emit();
      }
    });
  }

  delete(element: Group): void {
    this.errorMessage = '';
    this.dialog.open(ConfirmDialogComponent, {data: {message: t('groups.confirmDelete', {name: element.name})}})
      .afterClosed()
      .pipe(filter(Boolean))
      .subscribe(() => this.groupService.deleteGroup(element.id).subscribe({
        next: () => {
          this.loadGroups(); // Reload groups after deleting
          this.changed.emit();
        },
        error: (error) => {
          console.error("Error deleting group:", error);
          this.errorMessage = t('groups.deleteFailed', {name: element.name});
        }
      }));
  }
}
