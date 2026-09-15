import React from 'react';
import { Smartphone, Laptop, Shirt, Home, BookOpen, Layers } from 'lucide-react';
import { CATEGORIES } from '../api/mockData';

const categoryIcons = {
  All: Layers,
  Mobiles: Smartphone,
  Electronics: Laptop,
  Fashion: Shirt,
  Home: Home,
  Books: BookOpen,
};

export default function CategoryBar({ selectedCategory, onSelectCategory }) {
  return (
    <div className="bg-white rounded-lg shadow-sm border border-gray-200 mb-4 p-1.5">
      <div className="flex items-center justify-between sm:justify-center sm:gap-10 overflow-x-auto py-1">
        {CATEGORIES.map((category) => {
          const Icon = categoryIcons[category] || Layers;
          const isSelected = selectedCategory === category;
          return (
            <button
              key={category}
              onClick={() => onSelectCategory(category)}
              className={`flex flex-col items-center gap-1.5 min-w-[70px] py-1.5 px-3 rounded-lg group transition ${
                isSelected
                  ? 'text-indigo-600 bg-indigo-50/70 font-semibold'
                  : 'text-gray-600 hover:text-gray-900 hover:bg-gray-50'
              }`}
            >
              <div className={`p-2 rounded-lg transition ${
                isSelected
                  ? 'bg-indigo-600 text-white shadow-sm'
                  : 'bg-gray-100 text-gray-500 group-hover:text-gray-700'
              }`}>
                <Icon size={18} />
              </div>
              <span className="text-xs whitespace-nowrap">
                {category}
              </span>
            </button>
          );
        })}
      </div>
    </div>
  );
}
