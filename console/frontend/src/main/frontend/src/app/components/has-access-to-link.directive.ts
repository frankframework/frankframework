import { Directive, ElementRef, inject, Input, OnInit } from '@angular/core';
import { AuthService } from '../services/auth.service';
import { LinkName } from '../views/security-items/security-items.service';

@Directive({
  selector: '[appHasAccessToLink]',
})
export class HasAccessToLinkDirective implements OnInit {
  @Input() noAccessToLinkClassName = 'disabled';

  private linkNames!: LinkName[];
  private readonly authService: AuthService = inject(AuthService);
  private readonly elementRef: ElementRef<HTMLElement> = inject(ElementRef);

  @Input({ required: true, alias: 'appHasAccessToLink' }) set hasAccessToLink(linkNames: LinkName | LinkName[]) {
    this.linkNames = typeof linkNames === 'string' ? [linkNames] : linkNames;
  }

  ngOnInit(): void {
    const element = this.elementRef.nativeElement;
    element.classList.add(this.noAccessToLinkClassName);
    element.style.pointerEvents = 'none';
    element.tabIndex = -1;
    element.setAttribute('aria-disabled', 'true');

    this.authService.loadPermissions().then(() => {
      const hasAccess = this.linkNames.some((name) => this.authService.hasAccessToLink(name));

      if (!hasAccess) return;

      element.classList.remove(this.noAccessToLinkClassName);
      element.style.removeProperty('pointer-events');
      element.tabIndex = 0;
      element.removeAttribute('aria-disabled');
    });
  }
}
