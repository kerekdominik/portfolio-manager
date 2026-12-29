import {Component, Inject} from '@angular/core';
import {HttpErrorResponse} from '@angular/common/http';
import {Group, GroupService} from '../../../services/group.service';
import {reason} from '../../../services/reason';
import {t} from '../../../../core/i18n/i18n';
import {TranslatePipe} from '../../../../core/i18n/i18n.pipes';
import {FormsModule} from '@angular/forms';
import {MatFormField, MatLabel} from '@angular/material/form-field';
import {MatInput} from '@angular/material/input';
import {MatButton} from '@angular/material/button';
import {
  MAT_DIALOG_DATA,
  MatDialogActions,
  MatDialogContent,
  MatDialogRef,
  MatDialogTitle
} from '@angular/material/dialog';
import { FormErrorComponent } from '../../../../shared/components/form-error/form-error.component';

@Component({
  selector: 'app-add-group',
  standalone: true,
  imports: [
    FormErrorComponent,
    TranslatePipe,
    FormsModule,
    MatFormField,
    MatInput,
    MatButton,
    MatLabel,
    MatDialogTitle,
    MatDialogContent,
    MatDialogActions
  ],
  templateUrl: './group-dialog.component.html',
  styleUrl: './group-dialog.component.css'
})
export class GroupDialogComponent {
  groupName: string = '';
  isEditMode: boolean = false;
  groupId?: number;
  errorMessage = '';

  constructor(
    private readonly groupService: GroupService,
    private readonly dialogRef: MatDialogRef<GroupDialogComponent>,
    @Inject(MAT_DIALOG_DATA) public data: Group | null
  ) {
    if (data) {
      this.isEditMode = true;
      this.groupName = data.name;
      this.groupId = data.id;
    }
  }

  saveGroup() {
    this.errorMessage = '';
    if (this.isEditMode && this.groupId != null) {
      this.groupService.updateGroup(this.groupId, this.groupName).subscribe({
        next: () => this.dialogRef.close({ name: this.groupName, id: this.groupId }),
        error: (error) => this.showFailure(error)
      });
    } else {
      this.groupService.createGroup(this.groupName).subscribe({
        next: (createdGroup) => this.dialogRef.close(createdGroup),
        error: (error) => this.showFailure(error)
      });
    }
  }

  private showFailure(error: HttpErrorResponse): void {
    console.error('Saving failed:', error);
    this.errorMessage = reason(error, t('form.saveFailed'));
  }

  onCancel(): void {
    this.dialogRef.close();
  }
}
