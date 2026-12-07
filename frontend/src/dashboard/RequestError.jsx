export default function RequestError({ children, onRetry }) {
  return (
    <div className="notice" role="alert">
      <p>{children}</p>
      <button className="retry-button" type="button" onClick={onRetry}>Try again</button>
    </div>
  );
}
