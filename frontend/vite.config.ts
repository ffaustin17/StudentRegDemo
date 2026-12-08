
import { defineConfig } from 'vitest/config'
import react from '@vitejs/plugin-react'

// https://vitejs.dev/config/
export default defineConfig({
    plugins: [react()],
    server: {
        port: 5173,
        watch: {
            usePolling: true, // Forces Vite to notice saves even if OS signals fail
        },
        proxy: {
            // This redirects any frontend call to /api over to your Java server
            // Once this is containerized, we run into some localhost issues because
            // localhost usually refers to the current container.  Instead, we want to
            // link it to the container's name.
            // Also making this configurable to an environment variable in case it
            // needs to be changed later.
            '/api': {
                target: process.env.VITE_API_TARGET || 'http://localhost:8080',
                changeOrigin: true,
                secure: false,
            }
        },
        allowedHosts: [
            "frontend"
        ]
    },
    test: {
      environment: 'jsdom',
      globals: true,
      setupFiles: './src/setupTests.ts',
      coverage: {
        provider: 'v8',
        reporter: ['text', 'html', 'json-summary'],
        include: ['src/components/**/*.tsx', 'src/services/**/*.ts'],
        exclude: ['src/components/**/*.test.tsx', 'src/services/**/*.test.ts'],
      }
    }
})



/*
export default defineConfig({
    plugins: [react()],
    server: {
        watch: {
            usePolling: true, // This forces Vite to check files every X milliseconds
        },
    },
})

 */
