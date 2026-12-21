import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, OnInit, ChangeDetectionStrategy } from '@angular/core';
import { Router } from '@angular/router';
import { AppService } from '../../app.service';

@Component({
  selector: 'app-loading',
  imports: [],
  templateUrl: './loading.component.html',
  changeDetection: ChangeDetectionStrategy.Eager,
  styleUrls: ['./loading.component.scss'],
})
export class LoadingComponent implements OnInit {
  private readonly router: Router = inject(Router);
  private readonly appService: AppService = inject(AppService);

  ngOnInit(): void {
    this.appService.getServerHealth().subscribe({
      next: () => {
        this.router.navigate(['/status']);
      },
      error: (response: HttpErrorResponse) => {
        if (response.status == 401) return;
        // eslint-disable-next-line unicorn/prefer-ternary
        if (response.status == 503) {
          this.router.navigate(['/status']);
        } else {
          this.router.navigate(['/error']);
        }
      },
    });
  }
}
