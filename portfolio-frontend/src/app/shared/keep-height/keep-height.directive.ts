import { Directive, ElementRef, inject, Input } from '@angular/core';

/**
 * Keeps the element as high as it is for as long as its content is replaced by something shorter, such as a spinner.
 * Otherwise the browser would have to scroll up, and the user would lose their place.
 */
@Directive({
  selector: '[appKeepHeight]',
  standalone: true
})
export class KeepHeightDirective {
  private readonly element: HTMLElement = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;

  /** set before the content changes, because it is on the element around it */
  @Input({required: true}) set appKeepHeight(loading: boolean) {
    this.element.style.minHeight = loading ? getComputedStyle(this.element).height : '';
  }
}
