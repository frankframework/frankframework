import { Component, inject, ChangeDetectionStrategy } from '@angular/core';
import { AppService } from '../../../app.service';
import { FaIconComponent } from '@fortawesome/angular-fontawesome';
import { faBars } from '@fortawesome/free-solid-svg-icons';

@Component({
  selector: 'app-hamburger',
  template:
    '<button class="hamburger btn btn-primary" tabindex="0" (click)="toggle()"><fa-icon [icon]="faBars" /></button>',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [FaIconComponent],
})
export class HamburgerComponent {
  protected readonly faBars = faBars;
  private readonly appService: AppService = inject(AppService);

  toggle(): void {
    this.appService.toggleSidebar();
  }
}
