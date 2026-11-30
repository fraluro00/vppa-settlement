import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { describe, expect, it } from 'vitest';
import { PaginatorComponent } from './paginator.component';

@Component({
  imports: [PaginatorComponent],
  template: `<app-paginator
    [page]="page()"
    [size]="size()"
    [totalPages]="totalPages()"
    [totalElements]="totalElements()"
    [itemCount]="itemCount()"
    singular="aviso"
    plural="avisos"
    [sizes]="sizes"
    (pageChange)="pages.push($event)"
    (sizeChange)="sizesChosen.push($event)"
  />`,
})
class HostComponent {
  page = signal(0);
  size = signal(20);
  totalPages = signal(3);
  totalElements = signal(45);
  itemCount = signal(20);
  sizes = [5, 20];
  pages: number[] = [];
  sizesChosen: number[] = [];
}

function setup() {
  TestBed.configureTestingModule({ imports: [HostComponent] });
  const fixture = TestBed.createComponent(HostComponent);
  fixture.detectChanges();
  const el = fixture.nativeElement as HTMLElement;
  const q = (id: string) => el.querySelector(`[data-testid="${id}"]`) as HTMLElement;
  const info = () => el.querySelector('.paginator-info')!.textContent!.replace(/\s+/g, ' ').trim();
  return { fixture, host: fixture.componentInstance, el, q, info };
}

describe('PaginatorComponent', () => {
  it('muestra el rango visible y el total con el plural configurado', () => {
    const { info } = setup();
    expect(info()).toBe('Mostrando 1–20 de 45 avisos');
  });

  it('usa el singular cuando solo hay un elemento', () => {
    const { fixture, host, info } = setup();
    host.totalElements.set(1);
    host.totalPages.set(1);
    host.itemCount.set(1);
    fixture.detectChanges();
    expect(info()).toBe('Mostrando 1–1 de 1 aviso');
  });

  it('calcula el rango de una página intermedia y de la última', () => {
    const { fixture, host, info } = setup();
    host.page.set(1);
    fixture.detectChanges();
    expect(info()).toBe('Mostrando 21–40 de 45 avisos');
    host.page.set(2);
    host.itemCount.set(5);
    fixture.detectChanges();
    expect(info()).toBe('Mostrando 41–45 de 45 avisos');
  });

  it('muestra la página actual sobre el total', () => {
    const { fixture, host, q } = setup();
    host.page.set(1);
    fixture.detectChanges();
    expect(q('pagination-page').textContent?.trim()).toBe('2 / 3');
  });

  it('desactiva Anterior en la primera página y Siguiente en la última', () => {
    const { fixture, host, q } = setup();
    expect((q('pagination-prev') as HTMLButtonElement).disabled).toBe(true);
    expect((q('pagination-next') as HTMLButtonElement).disabled).toBe(false);
    host.page.set(2);
    fixture.detectChanges();
    expect((q('pagination-prev') as HTMLButtonElement).disabled).toBe(false);
    expect((q('pagination-next') as HTMLButtonElement).disabled).toBe(true);
  });

  it('emite la página contigua al pulsar Anterior y Siguiente', () => {
    const { fixture, host, q } = setup();
    host.page.set(1);
    fixture.detectChanges();
    q('pagination-next').click();
    q('pagination-prev').click();
    expect(host.pages).toEqual([2, 0]);
  });

  it('ofrece los tamaños configurados y marca el actual', () => {
    const { q } = setup();
    const select = q('page-size') as HTMLSelectElement;
    expect(Array.from(select.options).map((o) => o.value)).toEqual(['5', '20']);
    expect(select.value).toBe('20');
  });

  it('si el tamaño actual no está en la lista, lo añade ordenado y lo marca', () => {
    const { fixture, host, q } = setup();
    host.size.set(10);
    fixture.detectChanges();
    const select = q('page-size') as HTMLSelectElement;
    expect(Array.from(select.options).map((o) => o.value)).toEqual(['5', '10', '20']);
    expect(select.value).toBe('10');
  });

  it('no duplica el tamaño actual si ya está en la lista', () => {
    const { q } = setup();
    expect((q('page-size') as HTMLSelectElement).options).toHaveLength(2);
  });

  it('emite el tamaño elegido', () => {
    const { fixture, host, q } = setup();
    const select = q('page-size') as HTMLSelectElement;
    select.value = '5';
    select.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    expect(host.sizesChosen).toEqual([5]);
  });

  it('etiqueta el selector de tamaño a partir del plural', () => {
    const { q } = setup();
    expect(q('page-size').getAttribute('aria-label')).toBe('Avisos por página');
  });
});
