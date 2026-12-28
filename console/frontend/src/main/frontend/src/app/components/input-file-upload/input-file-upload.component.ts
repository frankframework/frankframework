import { Component, ElementRef, EventEmitter, Input, Output, ViewChild, ChangeDetectionStrategy } from '@angular/core';

@Component({
  selector: 'app-input-file-upload',
  templateUrl: './input-file-upload.component.html',
  styleUrls: ['./input-file-upload.component.scss'],
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [],
})
export class InputFileUploadComponent {
  @ViewChild('fileInput') fileInput!: ElementRef<HTMLInputElement>;
  @Output() fileUpdated = new EventEmitter<File | null>();
  @Input() inputId = 'input-file-upload';
  @Input() accept?: string;
  @Input() title?: string;

  onFilesChange(): void {
    this.handleFile(this.fileInput.nativeElement.files);
  }

  handleFile(files: FileList | null): void {
    if (!files || files.length === 0) {
      this.fileUpdated.emit(null);
      return;
    }
    this.fileUpdated.emit(files[0]); // Can only parse 1 file!
  }

  reset(): void {
    this.fileInput.nativeElement.value = '';
  }
}
