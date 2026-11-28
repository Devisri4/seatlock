import { Route, Routes } from 'react-router-dom';
import Footer from './components/Footer.jsx';
import Navbar from './components/Navbar.jsx';
import BookingPage from './pages/BookingPage.jsx';
import CheckoutPage from './pages/CheckoutPage.jsx';
import FindBookingPage from './pages/FindBookingPage.jsx';
import HomePage from './pages/HomePage.jsx';
import MoviePage from './pages/MoviePage.jsx';
import MyBookingsPage from './pages/MyBookingsPage.jsx';
import NotFoundPage from './pages/NotFoundPage.jsx';
import SeatsPage from './pages/SeatsPage.jsx';
import TicketPage from './pages/TicketPage.jsx';

export default function App() {
  return (
    <div className="flex min-h-screen flex-col">
      <Navbar />
      <main className="page-container flex-1 py-10 sm:py-14">
        <Routes>
          <Route path="/" element={<HomePage />} />
          <Route path="/movies/:slug" element={<MoviePage />} />
          <Route path="/shows/:showId" element={<SeatsPage />} />
          <Route path="/shows/:showId/checkout" element={<CheckoutPage />} />
          <Route path="/bookings" element={<MyBookingsPage />} />
          <Route path="/bookings/:reference" element={<BookingPage />} />
          <Route path="/find" element={<FindBookingPage />} />
          <Route path="/tickets/:ticketReference" element={<TicketPage />} />
          <Route path="*" element={<NotFoundPage />} />
        </Routes>
      </main>
      <Footer />
    </div>
  );
}
