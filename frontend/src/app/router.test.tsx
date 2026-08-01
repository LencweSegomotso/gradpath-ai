import { render, screen } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import LandingPage from '../pages/public/LandingPage'

describe('routing', () => {
  it('renders the landing page at /', () => {
    const router = createMemoryRouter(
      [{ path: '/', element: <LandingPage /> }],
      { initialEntries: ['/'] },
    )
    render(<RouterProvider router={router} />)

    expect(
      screen.getByRole('heading', { name: /gradpath ai/i }),
    ).toBeInTheDocument()
  })
})
