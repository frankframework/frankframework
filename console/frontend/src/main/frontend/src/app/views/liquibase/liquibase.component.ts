import { Component, computed, inject, Signal, ChangeDetectionStrategy } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { LaddaModule } from 'angular2-ladda';
import { FaIconComponent } from '@fortawesome/angular-fontawesome';
import { faArrowAltCircleLeft } from '@fortawesome/free-regular-svg-icons';

import { AppService, Configuration, ServerErrorResponse } from '../../app.service';
import { JdbcService } from '../jdbc/jdbc.service';
import { InputFileUploadComponent } from '../../components/input-file-upload/input-file-upload.component';
import { QuickSubmitFormDirective } from '../../components/quick-submit-form.directive';
import { HasAccessToLinkDirective } from '../../components/has-access-to-link.directive';
import { AuthService } from '../../services/auth.service';

type Form = {
  configuration: string;
};

@Component({
  selector: 'app-liquibase',
  imports: [
    FormsModule,
    InputFileUploadComponent,
    LaddaModule,
    QuickSubmitFormDirective,
    FaIconComponent,
    HasAccessToLinkDirective,
  ],
  templateUrl: './liquibase.component.html',
  changeDetection: ChangeDetectionStrategy.Eager,
  styleUrls: ['./liquibase.component.scss'],
})
export class LiquibaseComponent {
  protected form: Form = {
    configuration: '',
  };
  protected file: File | null = null;
  protected generateSql = false;
  protected error: string | null = null;
  protected result: string | null = null;
  protected filteredConfigurations: Signal<Configuration[]> = computed(() =>
    this.findFirstAvailabeConfiguration(this.appService.configurations()),
  );
  protected readonly faArrowAltCircleLeft = faArrowAltCircleLeft;

  private readonly appService: AppService = inject(AppService);
  private readonly jdbcService: JdbcService = inject(JdbcService);
  private readonly authService: AuthService = inject(AuthService);

  download(): void {
    window.open(`${this.appService.getServerPath()}iaf/api/jdbc/liquibase`);
  }

  submit(formData: Form): void {
    // The form can also be submitted with ctrl+enter, which the disabled button does not catch.
    if (!this.authService.hasAccessToLink('generateSQL')) return;

    if (!formData) formData = { configuration: '' };
    const fd = new FormData();
    this.generateSql = true;

    if (this.file) {
      fd.append('file', this.file as unknown as string);
    }

    fd.append('configuration', formData.configuration);

    this.jdbcService.postJdbcLiquibase(fd).subscribe({
      next: (returnData) => {
        this.error = null;
        this.generateSql = false;
        this.result = returnData.result;
      },
      error: (errorData: HttpErrorResponse) => {
        this.generateSql = false;
        try {
          const errorResponse = JSON.parse(errorData.error) as ServerErrorResponse | undefined;
          this.error = errorResponse ? errorResponse.error : errorData.message;
        } catch {
          this.error = errorData.message;
        }
        this.result = null;
      },
    }); // TODO no intercept
  }

  private findFirstAvailabeConfiguration(configurations: Configuration[]): Configuration[] {
    const filteredConfigurations = configurations.filter((item) => item.jdbcMigrator);

    for (const configuration of filteredConfigurations) {
      if (configuration.jdbcMigrator) {
        this.form.configuration = configuration.name;
        break;
      }
    }

    return filteredConfigurations;
  }
}
