import { Link } from 'react-router-dom';
import { useDocumentTitle } from '../lib';

export function NotFoundPage() {
  useDocumentTitle('Page not found');
  return (
    <div className="state">
      <h1>Page not found</h1>
      <p>The page you are looking for does not exist.</p>
      <Link to="/" className="btn btn-primary">
        Go to dashboard
      </Link>
    </div>
  );
}
