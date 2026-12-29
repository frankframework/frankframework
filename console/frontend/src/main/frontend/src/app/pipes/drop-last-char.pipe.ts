import { Pipe, PipeTransform } from '@angular/core';

@Pipe({
  name: 'dropLastChar',
})
export class DropLastCharPipe implements PipeTransform {
  transform(input: string): string {
    return input && input.length > 0 ? input.slice(0, Math.max(0, input.length - 1)) : input;
  }
}
