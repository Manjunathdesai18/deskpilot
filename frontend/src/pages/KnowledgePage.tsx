import { useEffect, useMemo, useState, type FormEvent } from 'react'
import { useSearchParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  ArrowUpRight,
  BookOpen,
  Clock3,
  CreditCard,
  Database,
  Lightbulb,
  Loader2,
  Package,
  Pencil,
  Plus,
  Search,
  Sparkles,
  Tag,
  Trash2,
  UserRound,
  Wrench,
} from 'lucide-react'
import { api } from '../lib/api'
import { useAuth } from '../lib/auth'
import { formatDate, humanize, timeAgo } from '../lib/format'
import type { Article } from '../lib/types'
import {
  EmptyState,
  ErrorState,
  Field,
  LoadingBlock,
  Modal,
  buttonPrimary,
  buttonSecondary,
  inputClass,
} from '../components/ui'
import { useToast } from '../components/Toast'

const DEFAULT_CATEGORIES = ['billing', 'technical', 'account', 'shipping', 'data', 'feature_request', 'general']

const CATEGORY_META: Record<string, { icon: typeof BookOpen; tone: string }> = {
  billing: { icon: CreditCard, tone: 'bg-emerald-50 text-emerald-600 ring-emerald-100' },
  technical: { icon: Wrench, tone: 'bg-sky-50 text-sky-600 ring-sky-100' },
  account: { icon: UserRound, tone: 'bg-violet-50 text-violet-600 ring-violet-100' },
  shipping: { icon: Package, tone: 'bg-amber-50 text-amber-600 ring-amber-100' },
  data: { icon: Database, tone: 'bg-rose-50 text-rose-600 ring-rose-100' },
  feature_request: { icon: Lightbulb, tone: 'bg-indigo-50 text-indigo-600 ring-indigo-100' },
  general: { icon: BookOpen, tone: 'bg-slate-100 text-slate-500 ring-slate-200' },
}

function readTime(body: string): number {
  return Math.max(1, Math.round(body.split(/\s+/).length / 200))
}

export default function KnowledgePage() {
  const { user } = useAuth()
  const { toast } = useToast()
  const queryClient = useQueryClient()
  const [params, setParams] = useSearchParams()
  const [search, setSearch] = useState('')
  const [category, setCategory] = useState('')
  const [viewing, setViewing] = useState<Article | null>(null)
  const [editing, setEditing] = useState<Article | 'new' | null>(null)

  const canManage = user?.role === 'ADMIN' || user?.role === 'AGENT'
  const canDelete = user?.role === 'ADMIN'

  const articlesQuery = useQuery({ queryKey: ['knowledge'], queryFn: api.listKnowledge })
  const articles = articlesQuery.data ?? []

  const openArticleId = params.get('article')
  useEffect(() => {
    if (!openArticleId || articles.length === 0) return
    const match = articles.find((article) => article.id === openArticleId)
    if (match) setViewing(match)
    const next = new URLSearchParams(params)
    next.delete('article')
    setParams(next, { replace: true })
    // Only react to the deep link or a fresh articles list.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [openArticleId, articles.length])

  useEffect(() => {
    if (viewing) {
      const updated = articles.find((article) => article.id === viewing.id)
      if (updated && updated !== viewing) setViewing(updated)
    }
  }, [articles, viewing])

  const categories = useMemo(() => {
    const set = new Set(DEFAULT_CATEGORIES)
    articles.forEach((article) => set.add(article.category))
    return Array.from(set)
  }, [articles])

  const counts = useMemo(() => {
    const map = new Map<string, number>()
    articles.forEach((article) => map.set(article.category, (map.get(article.category) ?? 0) + 1))
    return map
  }, [articles])

  const filtered = useMemo(() => {
    const term = search.trim().toLowerCase()
    return articles.filter((article) => {
      if (category && article.category !== category) return false
      if (!term) return true
      return (
        article.title.toLowerCase().includes(term) ||
        article.body.toLowerCase().includes(term) ||
        article.tags.some((tag) => tag.toLowerCase().includes(term))
      )
    })
  }, [articles, search, category])

  const deleteMutation = useMutation({
    mutationFn: (id: string) => api.deleteArticle(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['knowledge'] })
      toast('Article deleted.')
      setViewing(null)
    },
    onError: (error: Error) => toast(error.message, 'error'),
  })

  const viewedMeta = viewing ? CATEGORY_META[viewing.category] ?? CATEGORY_META.general : CATEGORY_META.general

  return (
    <div className="mx-auto w-full max-w-[1360px] px-4 pb-16 pt-7 sm:px-6 lg:px-8">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <div className="flex items-center gap-2">
            <span className="flex h-5 w-5 items-center justify-center rounded-md border border-line bg-white shadow-sm">
              <BookOpen className="h-3 w-3 text-slate-500" />
            </span>
            <p className="text-[9.5px] font-semibold uppercase tracking-[0.18em] text-slate-400">Grounding layer</p>
          </div>
          <h2 className="mt-2 text-[29px] font-semibold leading-tight tracking-[-0.03em] text-slate-900">
            Knowledge base
          </h2>
          <p className="mt-1.5 max-w-2xl text-[12.5px] leading-5 text-slate-500">
            The retrieval corpus behind every AI suggestion. Tenant-scoped, versioned, and cited inline when triage
            drafts a reply.
          </p>
        </div>
        <div className="flex items-center gap-2">
          <span className="hidden items-center gap-1.5 rounded-full border border-violet-100 bg-violet-50/70 px-2.5 py-1 text-[10px] font-medium text-violet-700 sm:inline-flex">
            <Sparkles className="h-3 w-3" />
            AI retriever live
          </span>
          {canManage && (
            <button type="button" className={buttonPrimary} onClick={() => setEditing('new')}>
              <Plus className="h-3.5 w-3.5" />
              New article
            </button>
          )}
        </div>
      </div>

      <div className="mt-5 rounded-2xl border border-line bg-white p-3 shadow-card">
        <div className="flex flex-col gap-2.5 lg:flex-row lg:items-center">
          <div className="relative min-w-0 flex-1">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <input
              value={search}
              onChange={(event) => setSearch(event.target.value)}
              placeholder="Search articles, tags, or symptoms…"
              className="h-10 w-full rounded-lg border border-line bg-[#fafafb] pl-9 pr-3 text-[12.5px] text-slate-700 outline-none transition placeholder:text-slate-400 focus:border-brand-400 focus:bg-white focus:ring-4 focus:ring-brand-500/10"
            />
          </div>
          <div className="no-scrollbar flex max-w-full items-center gap-1 overflow-x-auto">
            <button
              type="button"
              onClick={() => setCategory('')}
              className={`shrink-0 rounded-full px-2.5 py-1 text-[10.5px] font-medium transition ${
                category === ''
                  ? 'bg-ink-950 text-white'
                  : 'bg-white text-slate-500 ring-1 ring-line hover:text-slate-800'
              }`}
            >
              All
              <span className={`ml-1 tabular-nums ${category === '' ? 'text-white/50' : 'text-slate-400'}`}>
                {articles.length}
              </span>
            </button>
            {categories.map((item) => (
              <button
                key={item}
                type="button"
                onClick={() => setCategory(category === item ? '' : item)}
                className={`shrink-0 rounded-full px-2.5 py-1 text-[10.5px] font-medium capitalize transition ${
                  category === item
                    ? 'bg-ink-950 text-white'
                    : 'bg-white text-slate-500 ring-1 ring-line hover:text-slate-800'
                }`}
              >
                {item.replace('_', ' ')}
                <span className={`ml-1 tabular-nums ${category === item ? 'text-white/50' : 'text-slate-400'}`}>
                  {counts.get(item) ?? 0}
                </span>
              </button>
            ))}
          </div>
        </div>
      </div>

      <div className="mt-3 flex items-center gap-2 px-1 text-[10px] text-slate-400">
        <Sparkles className="h-3 w-3 text-violet-400" />
        {filtered.length} article{filtered.length === 1 ? '' : 's'} available to the triage retriever
        <span className="ml-auto hidden sm:inline">Updated automatically across every tenant</span>
      </div>

      {articlesQuery.isPending ? (
        <LoadingBlock label="Loading knowledge articles" />
      ) : articlesQuery.isError ? (
        <div className="mt-6">
          <ErrorState
            message={articlesQuery.error instanceof Error ? articlesQuery.error.message : 'The knowledge base could not be loaded.'}
            onRetry={() => void articlesQuery.refetch()}
          />
        </div>
      ) : filtered.length === 0 ? (
        <div className="mt-6">
          <EmptyState
            title={articles.length === 0 ? 'No articles yet' : 'No articles match'}
            description={
              articles.length === 0
                ? 'Add your first help-centre article so AI triage can ground its replies.'
                : 'Try another search term or category filter.'
            }
            action={
              canManage && articles.length === 0 ? (
                <button type="button" className={buttonSecondary} onClick={() => setEditing('new')}>
                  <Plus className="h-3.5 w-3.5" />
                  New article
                </button>
              ) : undefined
            }
          />
        </div>
      ) : (
        <div className="mt-4 grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
          {filtered.map((article) => {
            const meta = CATEGORY_META[article.category] ?? CATEGORY_META.general
            return (
              <button
                key={article.id}
                type="button"
                onClick={() => setViewing(article)}
                className="group flex flex-col rounded-2xl border border-line bg-white p-4 text-left shadow-card transition duration-200 hover:-translate-y-0.5 hover:border-brand-200 hover:shadow-[0_16px_40px_-24px_rgba(81,69,229,0.35)]"
              >
                <div className="flex items-center justify-between gap-2">
                  <span className={`inline-flex items-center gap-1.5 rounded-md px-1.5 py-0.5 text-[9px] font-semibold uppercase tracking-[0.08em] ring-1 ring-inset ${meta.tone}`}>
                    <meta.icon className="h-2.5 w-2.5" />
                    {article.category.replace('_', ' ')}
                  </span>
                  <span className="text-[9.5px] text-slate-400">{timeAgo(article.updatedAt)}</span>
                </div>
                <h3 className="mt-3 line-clamp-2 text-[13.5px] font-semibold leading-5 tracking-[-0.01em] text-slate-900 transition group-hover:text-brand-700">
                  {article.title}
                </h3>
                <p className="mt-1.5 line-clamp-3 flex-1 text-[11px] leading-[1.7] text-slate-500">{article.body}</p>
                <div className="mt-3 flex flex-wrap gap-1">
                  {article.tags.slice(0, 4).map((tag) => (
                    <span key={tag} className="inline-flex items-center gap-0.5 rounded bg-[#fafafb] px-1.5 py-0.5 text-[9px] text-slate-500 ring-1 ring-line/70">
                      <Tag className="h-2 w-2" />
                      {tag}
                    </span>
                  ))}
                </div>
                <div className="mt-3 flex items-center justify-between border-t border-line/70 pt-2.5 text-[9.5px] text-slate-400">
                  <span className="inline-flex items-center gap-1">
                    <Clock3 className="h-2.5 w-2.5" />
                    {readTime(article.body)} min read
                  </span>
                  <span className="inline-flex items-center gap-1 font-medium text-slate-400 transition group-hover:text-brand-600">
                    Open
                    <ArrowUpRight className="h-2.5 w-2.5 transition group-hover:-translate-y-0.5 group-hover:translate-x-0.5" />
                  </span>
                </div>
              </button>
            )
          })}
        </div>
      )}

      <Modal
        open={Boolean(viewing)}
        title={viewing?.title ?? 'Article'}
        description={viewing ? `${humanize(viewing.category)} · updated ${formatDate(viewing.updatedAt)}` : undefined}
        onClose={() => setViewing(null)}
        width="max-w-2xl"
      >
        {viewing && (
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <span className={`inline-flex items-center gap-1.5 rounded-md px-2 py-1 text-[9.5px] font-semibold uppercase tracking-[0.08em] ring-1 ring-inset ${viewedMeta.tone}`}>
                <viewedMeta.icon className="h-3 w-3" />
                {viewing.category.replace('_', ' ')}
              </span>
              <span className="text-[10px] text-slate-400">{readTime(viewing.body)} min read</span>
              <span className="text-slate-300">·</span>
              <span className="text-[10px] text-slate-400">Updated {formatDate(viewing.updatedAt)}</span>
            </div>
            <div className="mt-3 flex flex-wrap gap-1.5">
              {viewing.tags.map((tag) => (
                <span key={tag} className="inline-flex items-center gap-1 rounded-full bg-slate-100 px-2 py-0.5 text-[10px] text-slate-500">
                  <Tag className="h-2.5 w-2.5" />
                  {tag}
                </span>
              ))}
            </div>
            <div className="prose-ticket mt-4 text-[12.5px] leading-[1.85] text-slate-700">{viewing.body}</div>
            <div className="mt-5 flex flex-wrap items-center justify-between gap-2 border-t border-line pt-4">
              <p className="flex items-center gap-1.5 text-[10px] text-slate-400">
                <Sparkles className="h-3 w-3 text-violet-400" />
                This article is searchable by the AI triage retriever.
              </p>
              <div className="flex items-center gap-2">
                {canDelete && (
                  <button
                    type="button"
                    onClick={() => {
                      if (window.confirm('Delete this article? The AI retriever will stop citing it.')) {
                        deleteMutation.mutate(viewing.id)
                      }
                    }}
                    className="inline-flex items-center gap-1.5 rounded-lg px-2.5 py-1.5 text-[11px] font-medium text-rose-600 transition hover:bg-rose-50"
                  >
                    <Trash2 className="h-3 w-3" />
                    Delete
                  </button>
                )}
                {canManage && (
                  <button
                    type="button"
                    className={buttonSecondary}
                    onClick={() => {
                      setEditing(viewing)
                      setViewing(null)
                    }}
                  >
                    <Pencil className="h-3 w-3" />
                    Edit
                  </button>
                )}
              </div>
            </div>
          </div>
        )}
      </Modal>

      <ArticleDialog
        editing={editing}
        categories={categories}
        onClose={() => setEditing(null)}
        onSaved={(article) => {
          queryClient.invalidateQueries({ queryKey: ['knowledge'] })
          setEditing(null)
          setViewing(article)
          toast('Article saved — future triage runs can cite it.')
        }}
      />
    </div>
  )
}

function ArticleDialog({
  editing,
  categories,
  onClose,
  onSaved,
}: {
  editing: Article | 'new' | null
  categories: string[]
  onClose: () => void
  onSaved: (article: Article) => void
}) {
  const { toast } = useToast()
  const [title, setTitle] = useState('')
  const [body, setBody] = useState('')
  const [category, setCategory] = useState('general')
  const [tags, setTags] = useState('')

  useEffect(() => {
    if (!editing) return
    if (editing === 'new') {
      setTitle('')
      setBody('')
      setCategory('general')
      setTags('')
    } else {
      setTitle(editing.title)
      setBody(editing.body)
      setCategory(editing.category)
      setTags(editing.tags.join(', '))
    }
  }, [editing])

  const mutation = useMutation({
    mutationFn: () => {
      const payload = {
        title: title.trim(),
        body: body.trim(),
        category,
        tags: tags
          .split(',')
          .map((tag) => tag.trim())
          .filter(Boolean),
      }
      return editing && editing !== 'new' ? api.updateArticle(editing.id, payload) : api.createArticle(payload)
    },
    onSuccess: (saved) => onSaved(saved),
    onError: (error: Error) => toast(error.message, 'error'),
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    mutation.mutate()
  }

  return (
    <Modal
      open={Boolean(editing)}
      title={editing === 'new' ? 'New knowledge article' : 'Edit article'}
      description="Short, specific articles retrieve better. Include the symptoms and the resolution."
      onClose={onClose}
      width="max-w-2xl"
    >
      <form onSubmit={submit} className="space-y-4">
        <Field label="Title" hint={`${title.length}/300`}>
          <input
            className={inputClass}
            required
            maxLength={300}
            value={title}
            onChange={(event) => setTitle(event.target.value)}
            placeholder="How to reset a locked account"
            autoFocus
          />
        </Field>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Category">
            <select className={inputClass} value={category} onChange={(event) => setCategory(event.target.value)}>
              {categories.map((item) => (
                <option key={item} value={item}>
                  {item.replace('_', ' ')}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Tags" hint="comma separated">
            <input
              className={inputClass}
              value={tags}
              onChange={(event) => setTags(event.target.value)}
              placeholder="password, locked, login"
            />
          </Field>
        </div>
        <Field label="Article body" hint={`${body.length}/50000`}>
          <textarea
            className={`${inputClass} min-h-52 resize-y leading-6`}
            required
            maxLength={50_000}
            value={body}
            onChange={(event) => setBody(event.target.value)}
            placeholder="Explain the cause, the exact steps, and what to do if the first fix does not work."
          />
        </Field>
        <div className="flex items-center justify-end gap-2 border-t border-line pt-4">
          <button type="button" className={buttonSecondary} onClick={onClose}>
            Cancel
          </button>
          <button type="submit" className={buttonPrimary} disabled={mutation.isPending}>
            {mutation.isPending ? <Loader2 className="h-3.5 w-3.5 animate-spin" /> : null}
            {editing === 'new' ? 'Create article' : 'Save changes'}
          </button>
        </div>
      </form>
    </Modal>
  )
}
