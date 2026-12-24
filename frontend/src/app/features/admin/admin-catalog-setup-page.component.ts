import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Observable, forkJoin } from 'rxjs';
import { Brand, Category, Subcategory } from '../../core/models/api.models';
import { TaxonomyService } from '../../core/services/taxonomy.service';
import { ConfirmService } from '../../core/services/confirm.service';
import { apiErrorMessage } from '../../core/forms/api-field-errors';

type Tab = 'brands' | 'categories' | 'subcategories';
type Kind = 'brand' | 'category' | 'subcategory';

/** Spacing between display orders so a re-ordered list is renumbered 10, 20, 30, … */
const ORDER_STEP = 10;

@Component({
  selector: 'app-admin-catalog-setup-page',
  imports: [ReactiveFormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './admin-catalog-setup-page.component.html',
  styleUrl: './admin-catalog-setup-page.component.scss',
})
export class AdminCatalogSetupPageComponent implements OnInit {
  private readonly taxonomy = inject(TaxonomyService);
  private readonly confirm = inject(ConfirmService);

  readonly tab = signal<Tab>('brands');
  readonly brands = signal<Brand[]>([]);
  readonly categories = signal<Category[]>([]);
  readonly selectedCategoryId = signal<number | null>(null);
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly error = signal('');
  readonly notice = signal('');
  readonly editing = signal<{ kind: Kind; id: number } | null>(null);

  readonly newName = new FormControl('', {
    nonNullable: true,
    validators: [Validators.required, Validators.maxLength(100)],
  });
  readonly editName = new FormControl('', {
    nonNullable: true,
    validators: [Validators.required, Validators.maxLength(100)],
  });
  /** Without a [formGroup] a form does a native submit (a full page reload) and (ngSubmit) never fires. */
  readonly addForm = new FormGroup({ name: this.newName });
  readonly editForm = new FormGroup({ name: this.editName });

  readonly selectedCategory = computed(() =>
    this.categories().find((category) => category.id === this.selectedCategoryId()),
  );
  readonly subcategories = computed(() => this.selectedCategory()?.subcategories ?? []);

  ngOnInit(): void {
    this.reload();
  }

  show(tab: Tab): void {
    this.tab.set(tab);
    this.cancelEdit();
    this.newName.reset('');
    this.error.set('');
    this.notice.set('');
  }

  selectCategory(value: string): void {
    this.selectedCategoryId.set(value ? Number(value) : null);
    this.cancelEdit();
  }

  // ----- create -----
  create(): void {
    const name = this.newName.value.trim();
    if (!name || this.newName.invalid) {
      this.newName.markAsTouched();
      return;
    }
    const tab = this.tab();
    const request =
      tab === 'brands'
        ? this.taxonomy.createBrand({ name })
        : tab === 'categories'
          ? this.taxonomy.createCategory({ name })
          : this.selectedCategoryId() === null
            ? null
            : this.taxonomy.createSubcategory(this.selectedCategoryId()!, { name });
    if (!request) {
      this.error.set('Choose a category first.');
      return;
    }
    this.run(request, `“${name}” added.`, () => this.newName.reset(''), this.newName);
  }

  // ----- rename -----
  startEdit(kind: Kind, id: number, name: string): void {
    this.editing.set({ kind, id });
    this.editName.setValue(name);
    this.error.set('');
  }
  cancelEdit(): void {
    this.editing.set(null);
  }
  isEditing(kind: Kind, id: number): boolean {
    const current = this.editing();
    return current?.kind === kind && current.id === id;
  }
  saveEdit(): void {
    const current = this.editing();
    const name = this.editName.value.trim();
    if (!current || !name || this.editName.invalid) {
      this.editName.markAsTouched();
      return;
    }
    const request =
      current.kind === 'brand'
        ? this.taxonomy.updateBrand(current.id, { name })
        : current.kind === 'category'
          ? this.taxonomy.updateCategory(current.id, {
              name,
              description: this.categories().find((c) => c.id === current.id)?.description ?? null,
            })
          : this.taxonomy.updateSubcategory(current.id, { name });
    this.run(request, `Renamed to “${name}”.`, () => this.cancelEdit(), this.editName);
  }

  // ----- deactivate / reactivate -----
  deactivate(kind: Kind, id: number, name: string): void {
    const request =
      kind === 'brand'
        ? this.taxonomy.deactivateBrand(id)
        : kind === 'category'
          ? this.taxonomy.deactivateCategory(id)
          : this.taxonomy.deactivateSubcategory(id);
    this.run(request, `“${name}” deactivated. Existing products keep it.`);
  }
  reactivate(kind: Kind, id: number, name: string): void {
    const request =
      kind === 'brand'
        ? this.taxonomy.updateBrand(id, { name, active: true })
        : kind === 'category'
          ? this.taxonomy.updateCategory(id, {
              name,
              description: this.categories().find((c) => c.id === id)?.description ?? null,
              active: true,
            })
          : this.taxonomy.updateSubcategory(id, { name, active: true });
    this.run(request, `“${name}” is active again.`);
  }

  // ----- delete -----
  /** Permanent, unlike deactivate; the API refuses while live products still use the entry. */
  async remove(kind: 'category' | 'subcategory', id: number, name: string, subcategoryCount = 0): Promise<void> {
    if (this.busy()) return;
    const sure = await this.confirm.ask({
      title: `Delete this ${kind}?`,
      message:
        kind === 'category'
          ? `“${name}”${subcategoryCount ? ` and its ${subcategoryCount} ${subcategoryCount === 1 ? 'subcategory' : 'subcategories'}` : ''} will be removed permanently. This cannot be undone. A category that still has products cannot be deleted.`
          : `“${name}” will be removed permanently. This cannot be undone. A subcategory that still has products cannot be deleted.`,
      confirmLabel: `Delete ${kind}`,
      danger: true,
    });
    if (!sure) return;
    const request =
      kind === 'category' ? this.taxonomy.deleteCategory(id) : this.taxonomy.deleteSubcategory(id);
    this.run(request, `“${name}” deleted.`, () => this.cancelEdit());
  }

  // ----- reorder -----
  moveCategory(index: number, delta: -1 | 1): void {
    const list = this.categories().filter((category) => category.displayOrder < 9999);
    const target = index + delta;
    if (target < 0 || target >= list.length) return;
    const ordered = [...list];
    [ordered[index], ordered[target]] = [ordered[target], ordered[index]];
    const updates = ordered
      .map((category, position) => ({ category, order: (position + 1) * ORDER_STEP }))
      .filter(({ category, order }) => category.displayOrder !== order)
      .map(({ category, order }) =>
        this.taxonomy.updateCategory(category.id, {
          name: category.name,
          description: category.description,
          displayOrder: order,
        }),
      );
    this.runAll(updates, 'Order saved.');
  }
  moveSubcategory(index: number, delta: -1 | 1): void {
    const list = this.subcategories();
    const target = index + delta;
    if (target < 0 || target >= list.length) return;
    const ordered = [...list];
    [ordered[index], ordered[target]] = [ordered[target], ordered[index]];
    const updates = ordered
      .map((sub, position) => ({ sub, order: (position + 1) * ORDER_STEP }))
      .filter(({ sub, order }) => sub.displayOrder !== order)
      .map(({ sub, order }) =>
        this.taxonomy.updateSubcategory(sub.id, { name: sub.name, displayOrder: order }),
      );
    this.runAll(updates, 'Order saved.');
  }
  /** The category list without the "Uncategorised" fallback, which always stays last. */
  movable(): Category[] {
    return this.categories().filter((category) => category.displayOrder < 9999);
  }
  canMoveCategory(category: Category): boolean {
    return category.displayOrder < 9999;
  }

  private reload(): void {
    this.loading.set(true);
    forkJoin({
      brands: this.taxonomy.brands(true),
      categories: this.taxonomy.categories(true),
    }).subscribe({
      next: ({ brands, categories }) => {
        this.brands.set(brands);
        this.categories.set(categories);
        const selected = this.selectedCategoryId();
        if (selected === null || !categories.some((category) => category.id === selected)) {
          this.selectedCategoryId.set(categories[0]?.id ?? null);
        }
        this.loading.set(false);
      },
      error: (e) => {
        this.error.set(apiErrorMessage(e, 'Could not load the catalog setup.'));
        this.loading.set(false);
      },
    });
  }

  private run(
    request: Observable<unknown>,
    success: string,
    after?: () => void,
    control?: FormControl<string>,
  ): void {
    if (this.busy()) return;
    this.busy.set(true);
    this.error.set('');
    this.notice.set('');
    request.subscribe({
      next: () => {
        this.busy.set(false);
        this.notice.set(success);
        after?.();
        this.reload();
      },
      error: (e: { message?: string; fieldErrors?: { field: string; message: string }[] }) => {
        this.busy.set(false);
        const nameError = e.fieldErrors?.find((field) => field.field === 'name');
        if (nameError && control) {
          control.setErrors({ server: nameError.message });
          control.markAsTouched();
        } else {
          this.error.set(apiErrorMessage(e, 'That change could not be saved.'));
        }
      },
    });
  }

  private runAll(requests: Observable<unknown>[], success: string): void {
    if (!requests.length || this.busy()) return;
    this.busy.set(true);
    this.error.set('');
    forkJoin(requests).subscribe({
      next: () => {
        this.busy.set(false);
        this.notice.set(success);
        this.reload();
      },
      error: (e) => {
        this.busy.set(false);
        this.error.set(apiErrorMessage(e, 'Could not save the new order.'));
        this.reload();
      },
    });
  }

  serverError(control: FormControl<string>): string {
    const message = control.getError('server');
    return typeof message === 'string' ? message : '';
  }
}
