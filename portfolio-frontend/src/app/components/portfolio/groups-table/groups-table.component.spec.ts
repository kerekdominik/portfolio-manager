import { ComponentFixture, TestBed } from '@angular/core/testing';

import { GroupsTableComponent } from './groups-table.component';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { MatDialog, MatDialogRef } from '@angular/material/dialog';
import { of } from 'rxjs';

describe('GroupsTableComponent', () => {
  let component: GroupsTableComponent;
  let fixture: ComponentFixture<GroupsTableComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [GroupsTableComponent],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([])
      ]
    })
    .compileComponents();

    fixture = TestBed.createComponent(GroupsTableComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('deletes a group only after confirmation, then reports the change', () => {
    const http = TestBed.inject(HttpTestingController);
    const open = spyOn(TestBed.inject(MatDialog), 'open');
    const changed = jasmine.createSpy('changed');
    component.changed.subscribe(changed);

    open.and.returnValue({afterClosed: () => of(false)} as MatDialogRef<unknown>);
    component.delete({id: 7, name: 'Tech'});
    http.expectNone('/api/groups/7');

    open.and.returnValue({afterClosed: () => of(true)} as MatDialogRef<unknown>);
    component.delete({id: 7, name: 'Tech'});
    http.expectOne({method: 'DELETE', url: '/api/groups/7'}).flush({});

    expect(changed).toHaveBeenCalled();
  });
});
