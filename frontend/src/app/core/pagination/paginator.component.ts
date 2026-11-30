import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';

/** Paginador de tablas: rango visible, tamaño de página y anterior/siguiente. Estilos en `styles.scss` (.paginator*). */
@Component({
  selector: 'app-paginator',
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './paginator.component.html',
  host: { class: 'paginator' },
})
export class PaginatorComponent {
  readonly page = input.required<number>();
  readonly size = input.required<number>();
  readonly totalPages = input.required<number>();
  readonly totalElements = input.required<number>();
  /** Filas que muestra la página actual. */
  readonly itemCount = input.required<number>();
  readonly singular = input.required<string>();
  readonly plural = input.required<string>();
  readonly sizes = input<readonly number[]>([10, 20, 50]);

  readonly pageChange = output<number>();
  readonly sizeChange = output<number>();

  /** Los tamaños configurados; si el actual no está entre ellos, se añade (ordenado) para poder marcarlo. */
  protected readonly sizeOptions = computed(() => {
    const sizes = this.sizes();
    const size = this.size();
    return sizes.includes(size) ? sizes : [...sizes, size].sort((a, b) => a - b);
  });

  protected readonly from = computed(() => this.page() * this.size() + 1);
  protected readonly to = computed(() => this.page() * this.size() + this.itemCount());
  protected readonly noun = computed(() =>
    this.totalElements() === 1 ? this.singular() : this.plural(),
  );
  protected readonly sizeLabel = computed(() => {
    const plural = this.plural();
    return `${plural.charAt(0).toLocaleUpperCase('es-ES')}${plural.slice(1)} por página`;
  });

  protected onSizeChange(event: Event): void {
    this.sizeChange.emit(Number((event.target as HTMLSelectElement).value));
  }
}
