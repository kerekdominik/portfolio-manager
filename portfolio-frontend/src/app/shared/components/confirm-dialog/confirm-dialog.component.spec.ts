import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { provideNoopAnimations } from '@angular/platform-browser/animations';

import { ConfirmDialogComponent } from './confirm-dialog.component';

describe('ConfirmDialogComponent', () => {
  it('says what will be deleted and answers yes only on the delete button', () => {
    const ref = jasmine.createSpyObj('MatDialogRef', ['close']);
    TestBed.configureTestingModule({
      imports: [ConfirmDialogComponent],
      providers: [
        provideNoopAnimations(),
        {provide: MatDialogRef, useValue: ref},
        {provide: MAT_DIALOG_DATA, useValue: {message: 'Delete the group Tech?'}}
      ]
    });
    const fixture = TestBed.createComponent(ConfirmDialogComponent);
    fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;

    expect(root.textContent).toContain('Delete the group Tech?');
    root.querySelector<HTMLButtonElement>('button.confirm')!.click();
    expect(ref.close).toHaveBeenCalledWith(true);
  });
});
