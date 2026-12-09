import { useState, type FormEvent } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useNavigate } from 'react-router-dom'
import { Loader2, Plus } from 'lucide-react'
import { api } from '../lib/api'
import { useToast } from './Toast'
import { Field, Modal, buttonPrimary, buttonSecondary, inputClass } from './ui'
import type { TicketPriority } from '../lib/types'

interface Props {
  open: boolean
  onClose: () => void
}

export function NewTicketDialog({ open, onClose }: Props) {
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  const { toast } = useToast()
  const [subject, setSubject] = useState('')
  const [description, setDescription] = useState('')
  const [requesterName, setRequesterName] = useState('')
  const [requesterEmail, setRequesterEmail] = useState('')
  const [priority, setPriority] = useState<TicketPriority>('NORMAL')
  const [tags, setTags] = useState('')

  const mutation = useMutation({
    mutationFn: () =>
      api.createTicket({
        subject,
        description,
        requesterName,
        requesterEmail,
        priority,
        tags: tags
          .split(',')
          .map((tag) => tag.trim())
          .filter(Boolean),
      }),
    onSuccess: (created) => {
      queryClient.invalidateQueries({ queryKey: ['tickets'] })
      queryClient.invalidateQueries({ queryKey: ['analytics'] })
      toast('Ticket created — AI triage is on it.')
      onClose()
      reset()
      navigate(`/tickets/${created.ticket.id}`)
    },
    onError: (error: Error) => toast(error.message, 'error'),
  })

  function reset() {
    setSubject('')
    setDescription('')
    setRequesterName('')
    setRequesterEmail('')
    setPriority('NORMAL')
    setTags('')
  }

  function onSubmit(event: FormEvent) {
    event.preventDefault()
    mutation.mutate()
  }

  return (
    <Modal
      open={open}
      onClose={() => {
        onClose()
      }}
      title="Create a ticket"
      description="Manual tickets still flow through AI triage, SLA timers, and the live inbox."
      width="max-w-2xl"
    >
      <form onSubmit={onSubmit} className="space-y-4">
        <Field label="Subject">
          <input
            className={inputClass}
            required
            maxLength={300}
            value={subject}
            onChange={(event) => setSubject(event.target.value)}
            placeholder="Short summary of the issue"
            autoFocus
          />
        </Field>

        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Requester name">
            <input
              className={inputClass}
              required
              maxLength={120}
              value={requesterName}
              onChange={(event) => setRequesterName(event.target.value)}
              placeholder="Priya Raman"
            />
          </Field>
          <Field label="Requester email">
            <input
              className={inputClass}
              required
              type="email"
              value={requesterEmail}
              onChange={(event) => setRequesterEmail(event.target.value)}
              placeholder="priya@example.com"
            />
          </Field>
        </div>

        <Field label="Description" hint={`${description.length}/50000`}>
          <textarea
            className={`${inputClass} min-h-32 resize-y`}
            required
            maxLength={50_000}
            value={description}
            onChange={(event) => setDescription(event.target.value)}
            placeholder="What happened, what did they try, and what outcome do they need?"
          />
        </Field>

        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Priority">
            <select
              className={inputClass}
              value={priority}
              onChange={(event) => setPriority(event.target.value as TicketPriority)}
            >
              <option value="LOW">Low</option>
              <option value="NORMAL">Normal</option>
              <option value="HIGH">High</option>
              <option value="URGENT">Urgent</option>
            </select>
          </Field>
          <Field label="Tags" hint="comma separated">
            <input
              className={inputClass}
              value={tags}
              onChange={(event) => setTags(event.target.value)}
              placeholder="billing, refund"
            />
          </Field>
        </div>

        <div className="flex items-center justify-end gap-2 border-t border-line pt-4">
          <button type="button" className={buttonSecondary} onClick={onClose}>
            Cancel
          </button>
          <button type="submit" className={buttonPrimary} disabled={mutation.isPending}>
            {mutation.isPending ? <Loader2 className="h-4 w-4 animate-spin" /> : <Plus className="h-4 w-4" />}
            Create ticket
          </button>
        </div>
      </form>
    </Modal>
  )
}
